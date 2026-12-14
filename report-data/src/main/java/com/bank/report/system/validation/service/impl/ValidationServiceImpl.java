package com.bank.report.system.validation.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.metadata.util.TableNaming;
import com.bank.report.system.report.dto.ExportFile;
import com.bank.report.system.report.entity.ReportBatch;
import com.bank.report.system.report.entity.SysReportGeneration;
import com.bank.report.system.report.gateway.ValidationGateway;
import com.bank.report.system.report.mapper.ReportBatchMapper;
import com.bank.report.system.report.mapper.SysReportGenerationMapper;
import com.bank.report.system.report.util.ReportPeriod;
import com.bank.report.system.report.util.XlsxWriter;
import com.bank.report.common.api.auth.ModelPermissionChecker;
import com.bank.report.system.validation.dto.PeriodValidationRequest;
import com.bank.report.system.validation.dto.PeriodValidationResult;
import com.bank.report.system.validation.dto.RealtimeRequest;
import com.bank.report.system.validation.dto.ResultQuery;
import com.bank.report.system.validation.dto.ValidationFailureVO;
import com.bank.report.system.validation.dto.ValidationResultVO;
import com.bank.report.system.validation.dto.ValidationQuery;
import com.bank.report.system.validation.dto.ValidationRunRequest;
import com.bank.report.system.validation.engine.ExpressionEvaluator;
import com.bank.report.system.validation.entity.ValidationResult;
import com.bank.report.system.validation.entity.ValidationTask;
import com.bank.report.system.validation.mapper.ValidationResultMapper;
import com.bank.report.system.validation.mapper.ValidationTaskMapper;
import com.bank.report.system.validation.service.ValidationService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.ResultSetMetaData;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class ValidationServiceImpl implements ValidationService {

    private static final Logger log = LoggerFactory.getLogger(ValidationServiceImpl.class);

    private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,62}$");
    /** 字段级简写表达式：">= 0"、"> 100" 等 */
    private static final Pattern SHORTHAND = Pattern.compile("^\\s*(>=|<=|!=|<>|==|=|>|<)\\s*(.+)$", Pattern.DOTALL);
    /** 聚合表达式：SUM(FIELD) / PREV_SUM(FIELD) / CUR_COUNT(*) */
    private static final Pattern AGG = Pattern.compile("\\b(PREV_|CUR_)?(SUM|AVG|MAX|MIN|COUNT)\\s*\\(\\s*([A-Za-z_][A-Za-z0-9_]*|\\*)\\s*\\)",
            Pattern.CASE_INSENSITIVE);

    private static final String SQL_INSERT_RESULT = "INSERT INTO SYS_VALIDATION_RESULT "
            + "(ID, TASK_ID, BATCH_ID, MODULE_ID, MODEL_ID, DATA_ID, ROW_NO, RULE_ID, RULE_CODE, RULE_NAME,"
            + " RULE_LEVEL, FIELD_CODE, FIELD_VALUE, ERROR_LEVEL, ERROR_MSG, SUGGESTION, RUN_MODE, STATUS,"
            + " CREATE_TIME, DELETED) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,0)";

    /** 按「报表 + 期次」校验的结果插入（带 PERIOD） */
    private static final String SQL_INSERT_PERIOD_RESULT = "INSERT INTO SYS_VALIDATION_RESULT "
            + "(ID, TASK_ID, BATCH_ID, MODULE_ID, MODEL_ID, DATA_ID, ROW_NO, RULE_ID, RULE_CODE, RULE_NAME,"
            + " RULE_LEVEL, FIELD_CODE, FIELD_VALUE, ERROR_LEVEL, ERROR_MSG, SUGGESTION, RUN_MODE, STATUS, PERIOD,"
            + " CREATE_TIME, DELETED) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,0)";

    private static final int FETCH_SIZE = 500;
    private static final int MAX_ROWS = 50000;
    private static final int FLUSH_SIZE = 200;
    private static final String XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("gbaseJdbcTemplate")
    private JdbcTemplate gbaseJdbcTemplate;
    @Autowired private ReportBatchMapper batchMapper;
    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private ValidationTaskMapper taskMapper;
    @Autowired private ValidationResultMapper resultMapper;
    @Autowired private SysReportGenerationMapper generationMapper;
    @Autowired private ModelPermissionChecker modelPermissionService;

    // ---------------- 批量校验 ----------------

    @Override
    public ValidationTask run(ValidationRunRequest request) {
        return runInternal(request, "BATCH");
    }

    private ValidationTask runInternal(ValidationRunRequest request, String mode) {
        if (request == null || !StringUtils.hasText(request.getBatchId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择需要校验的报送批次");
        }
        ReportBatch batch = batchMapper.selectById(request.getBatchId());
        if (batch == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "报送批次不存在");
        }
        LoginUser user = UserContext.get();
        ValidationTask task = new ValidationTask();
        task.setBatchId(batch.getId());
        task.setModuleId(batch.getModuleId());
        task.setModelId(request.getModelId());
        task.setRunMode(mode);
        task.setStatus("RUNNING");
        task.setTotalCount(0);
        task.setCheckCount(0);
        task.setErrorCount(0);
        task.setWarnCount(0);
        task.setInfoCount(0);
        task.setCostMs(0L);
        task.setStartTime(LocalDateTime.now());
        task.setOperatorId(user == null ? null : user.getUserId());
        task.setOperatorName(user == null ? null : user.getRealName());
        taskMapper.insert(task);

        long begin = System.currentTimeMillis();
        RunStat stat = new RunStat();
        try {
            List<MetaLookupApi.ModelBrief> models = loadModels(batch.getModuleId(), request.getModelId());
            if (models.isEmpty()) {
                stat.summary = "该模块尚未配置数据模型，无需校验";
            } else {
                List<Object[]> buffer = new ArrayList<>();
                for (MetaLookupApi.ModelBrief model : models) {
                    executeModel(task, batch, model, stat, buffer);
                    flush(buffer);
                }
                flush(buffer);
                stat.summary = String.format("校验完成：扫描 %d 行，执行 %d 次判定，发现 %d 个错误 / %d 个警告 / %d 个提示%s",
                        stat.rows, stat.checks, stat.errors, stat.warns, stat.infos,
                        stat.truncated ? "（数据量超过 " + MAX_ROWS + " 行，仅校验前 " + MAX_ROWS + " 行）" : "");
            }
            task.setStatus("SUCCESS");
        } catch (Exception e) {
            log.error("批量校验执行失败 batchId={}", batch.getId(), e);
            task.setStatus("FAILED");
            stat.summary = truncate("执行失败：" + e.getMessage(), 2000);
        }
        task.setTotalCount(stat.rows);
        task.setCheckCount(stat.checks);
        task.setErrorCount(stat.errors);
        task.setWarnCount(stat.warns);
        task.setInfoCount(stat.infos);
        task.setEndTime(LocalDateTime.now());
        task.setCostMs(System.currentTimeMillis() - begin);
        task.setMessage(stat.summary);
        taskMapper.updateById(task);
        return task;
    }

    private void executeModel(ValidationTask task, ReportBatch batch, MetaLookupApi.ModelBrief model, RunStat stat, List<Object[]> buffer) {
        String table = tableName(model);
        if (table == null) {
            return;
        }
        JdbcTemplate jdbc = jdbcOf(model);
        List<MetaLookupApi.FieldBrief> fields = metaLookupApi.fieldsOfModel(model.getId());
        if (fields.isEmpty()) {
            return;
        }
        List<String> codes = fields.stream()
                .map(f -> f.getFieldCode() == null ? null : f.getFieldCode().toUpperCase())
                .filter(c -> c != null && SAFE_IDENT.matcher(c).matches())
                .distinct()
                .collect(Collectors.toList());
        if (codes.isEmpty()) {
            return;
        }
        List<MetaLookupApi.RuleBrief> rules = loadRules(batch.getModuleId(), model.getId());
        List<MetaLookupApi.RuleBrief> rowRules = new ArrayList<>();
        List<MetaLookupApi.RuleBrief> tableRules = new ArrayList<>();
        for (MetaLookupApi.RuleBrief rule : rules) {
            String level = levelOf(rule);
            if ("FIELD".equals(level) || "ROW".equals(level)) {
                rowRules.add(rule);
            } else {
                tableRules.add(rule);
            }
        }

        // 行级：字段级 + 行内逻辑
        if (!rowRules.isEmpty()) {
            Set<String> brokenRules = new HashSet<>();
            List<String> resolvedExpressions = new ArrayList<>();
            List<String> expressionErrors = new ArrayList<>();
            for (MetaLookupApi.RuleBrief rule : rowRules) {
                try {
                    resolvedExpressions.add(resolveExpression(rule));
                    expressionErrors.add(null);
                } catch (ExpressionEvaluator.ExpressionException e) {
                    resolvedExpressions.add(null);
                    expressionErrors.add(e.getMessage());
                }
            }
            int offset = 0;
            int modelRow = 0;
            while (true) {
                List<Map<String, Object>> rows = fetchRows(table, batch.getId(), offset, jdbc);
                if (rows.isEmpty()) {
                    break;
                }
                for (Map<String, Object> row : rows) {
                    stat.rows++;
                    modelRow++;
                    Map<String, Object> vars = rowVars(codes, row);
                    String dataId = row.get("ID") == null ? null : String.valueOf(row.get("ID"));
                    for (int i = 0; i < rowRules.size(); i++) {
                        MetaLookupApi.RuleBrief rule = rowRules.get(i);
                        String resolveError = expressionErrors.get(i);
                        if (resolveError != null) {
                            if (brokenRules.add(rule.getId())) {
                                addIssue(buffer, stat, task, batch, model, dataId, modelRow, rule,
                                        levelOf(rule), rule.getTargetField(), null, "INFO",
                                        "规则配置有误：" + resolveError);
                            }
                            continue;
                        }
                        String expression = resolvedExpressions.get(i);
                        try {
                            stat.checks++;
                            // 规则口径：满足规则表达式即判定为「校验不通过」
                            if (ExpressionEvaluator.test(expression, vars)) {
                                String field = rule.getTargetField();
                                Object value = field == null ? null : row.get(field.toUpperCase());
                                addIssue(buffer, stat, task, batch, model, dataId, modelRow, rule,
                                        levelOf(rule), field, value == null ? null : String.valueOf(value),
                                        normalizeLevel(rule.getErrorLevel()),
                                        StringUtils.hasText(rule.getErrorMessage()) ? rule.getErrorMessage() : ("规则 " + rule.getRuleCode() + " 未通过"));
                            }
                        } catch (ExpressionEvaluator.ExpressionException e) {
                            if (brokenRules.add(rule.getId())) {
                                addIssue(buffer, stat, task, batch, model, dataId, modelRow, rule,
                                        levelOf(rule), rule.getTargetField(), null, "INFO",
                                        "规则配置有误：" + e.getMessage());
                            }
                        }
                    }
                }
                if (rows.size() < FETCH_SIZE) {
                    break;
                }
                offset += FETCH_SIZE;
                if (stat.rows >= MAX_ROWS) {
                    stat.truncated = true;
                    break;
                }
            }
        }

        // 表级：表间勾稽 + 跨期衔接 + 跨模块预留
        for (MetaLookupApi.RuleBrief rule : tableRules) {
            String level = levelOf(rule);
            try {
                if ("MODULE".equals(level) || "CROSS_MODULE".equals(level)) {
                    addIssue(buffer, stat, task, batch, model, null, null, rule, "MODULE",
                            rule.getTargetField(), null, "INFO", "跨模块一致性校验暂未启用（规则已保留）");
                    continue;
                }
                String prevBatchId = null;
                if ("PERIOD".equals(level)) {
                    prevBatchId = previousBatchId(batch);
                    if (prevBatchId == null) {
                        continue;
                    }
                }
                String expression = resolveAggregates(rule.getExpression(), batch.getId(), prevBatchId, table, codes, jdbcOf(model));
                stat.checks++;
                // 规则口径：满足规则表达式即判定为「校验不通过」
                if (ExpressionEvaluator.test(expression, Collections.emptyMap())) {
                    addIssue(buffer, stat, task, batch, model, null, null, rule, level,
                            rule.getTargetField(), null, normalizeLevel(rule.getErrorLevel()),
                            StringUtils.hasText(rule.getErrorMessage()) ? rule.getErrorMessage() : ("规则 " + rule.getRuleCode() + " 未通过"));
                }
            } catch (ExpressionEvaluator.ExpressionException e) {
                addIssue(buffer, stat, task, batch, model, null, null, rule, level,
                        rule.getTargetField(), null, "INFO", "规则配置有误：" + e.getMessage());
            }
        }
    }

    private void addIssue(List<Object[]> buffer, RunStat stat, ValidationTask task, ReportBatch batch, MetaLookupApi.ModelBrief model,
                          String dataId, Integer rowNo, MetaLookupApi.RuleBrief rule, String ruleLevel, String fieldCode,
                          String fieldValue, String errorLevel, String message) {
        if ("ERROR".equals(errorLevel)) {
            stat.errors++;
        } else if ("WARN".equals(errorLevel)) {
            stat.warns++;
        } else {
            stat.infos++;
        }
        buffer.add(new Object[]{
                UUID.randomUUID().toString().replace("-", ""),
                task.getId(),
                batch.getId(),
                batch.getModuleId(),
                model.getId(),
                dataId,
                rowNo,
                rule.getId(),
                rule.getRuleCode(),
                truncate(rule.getRuleName(), 200),
                ruleLevel,
                fieldCode,
                truncate(fieldValue, 500),
                errorLevel,
                truncate(message, 1000),
                truncate(rule.getRemark(), 500),
                task.getRunMode(),
                "OPEN",
                LocalDateTime.now()
        });
        if (buffer.size() >= FLUSH_SIZE) {
            flush(buffer);
        }
    }

    private void flush(List<Object[]> buffer) {
        if (buffer.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(SQL_INSERT_RESULT, buffer);
        buffer.clear();
    }

    // ---------------- 实时校验 ----------------

    @Override
    public List<ValidationResult> realtime(RealtimeRequest request) {
        if (request == null || !StringUtils.hasText(request.getBatchId())
                || !StringUtils.hasText(request.getModelId()) || !StringUtils.hasText(request.getDataId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "实时校验参数不完整");
        }
        ReportBatch batch = batchMapper.selectById(request.getBatchId());
        if (batch == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "报送批次不存在");
        }
        MetaLookupApi.ModelBrief model = metaLookupApi.model(request.getModelId());
        if (model == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "数据模型不存在");
        }
        String table = tableName(model);
        if (table == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "数据模型未配置表名");
        }
        List<MetaLookupApi.FieldBrief> fields = metaLookupApi.fieldsOfModel(model.getId());
        List<String> codes = fields.stream()
                .map(f -> f.getFieldCode() == null ? null : f.getFieldCode().toUpperCase())
                .filter(c -> c != null && SAFE_IDENT.matcher(c).matches())
                .distinct()
                .collect(Collectors.toList());
        Map<String, Object> row = fetchRow(table, batch.getId(), request.getDataId(), jdbcOf(model));
        if (row == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "待校验数据不存在，请先保存");
        }

        jdbcTemplate.update("DELETE FROM SYS_VALIDATION_RESULT WHERE DATA_ID = ? AND RUN_MODE = 'REALTIME'", request.getDataId());

        List<ValidationResult> issues = new ArrayList<>();
        Map<String, Object> vars = rowVars(codes, row);
        for (MetaLookupApi.RuleBrief rule : loadRules(batch.getModuleId(), model.getId())) {
            String level = levelOf(rule);
            if (!"FIELD".equals(level) && !"ROW".equals(level)) {
                continue;
            }
            try {
                String expression = resolveExpression(rule);
                // 规则口径：满足规则表达式即判定为「校验不通过」
                if (ExpressionEvaluator.test(expression, vars)) {
                    issues.add(buildResult(null, batch, model, request.getDataId(), null, rule, level,
                            rule.getTargetField(),
                            rule.getTargetField() == null ? null : row.get(rule.getTargetField().toUpperCase()),
                            normalizeLevel(rule.getErrorLevel()),
                            StringUtils.hasText(rule.getErrorMessage()) ? rule.getErrorMessage() : ("规则 " + rule.getRuleCode() + " 未通过"),
                            "REALTIME"));
                }
            } catch (ExpressionEvaluator.ExpressionException e) {
                issues.add(buildResult(null, batch, model, request.getDataId(), null, rule, level,
                        rule.getTargetField(), null, "INFO", "规则配置有误：" + e.getMessage(), "REALTIME"));
            }
        }
        for (ValidationResult issue : issues) {
            resultMapper.insert(issue);
        }
        return issues;
    }

    @Override
    public List<ValidationResult> realtimeResults(String dataId) {
        if (!StringUtils.hasText(dataId)) {
            return Collections.emptyList();
        }
        return resultMapper.selectList(new QueryWrapper<ValidationResult>()
                .eq("DATA_ID", dataId).eq("RUN_MODE", "REALTIME").eq("DELETED", 0)
                .orderByAsc("ERROR_LEVEL"));
    }

    private ValidationResult buildResult(String taskId, ReportBatch batch, MetaLookupApi.ModelBrief model, String dataId, Integer rowNo,
                                         MetaLookupApi.RuleBrief rule, String ruleLevel, String fieldCode, Object fieldValue,
                                         String errorLevel, String message, String runMode) {
        ValidationResult r = new ValidationResult();
        r.setTaskId(taskId);
        r.setBatchId(batch.getId());
        r.setModuleId(batch.getModuleId());
        r.setModelId(model.getId());
        r.setDataId(dataId);
        r.setRowNo(rowNo);
        r.setRuleId(rule.getId());
        r.setRuleCode(rule.getRuleCode());
        r.setRuleName(truncate(rule.getRuleName(), 200));
        r.setRuleLevel(ruleLevel);
        r.setFieldCode(fieldCode);
        r.setFieldValue(truncate(fieldValue == null ? null : String.valueOf(fieldValue), 500));
        r.setErrorLevel(errorLevel);
        r.setErrorMsg(truncate(message, 1000));
        r.setSuggestion(truncate(rule.getRemark(), 500));
        r.setRunMode(runMode);
        r.setStatus("OPEN");
        r.setCreateTime(LocalDateTime.now());
        r.setDeleted(0);
        return r;
    }

    // ---------------- 查询与处理 ----------------

    @Override
    public PageResult<ValidationTask> taskPage(ValidationQuery query) {
        QueryWrapper<ValidationTask> w = new QueryWrapper<>();
        if (StringUtils.hasText(query.getBatchId())) {
            w.eq("BATCH_ID", query.getBatchId());
        }
        if (StringUtils.hasText(query.getModuleId())) {
            w.eq("MODULE_ID", query.getModuleId());
        }
        if (StringUtils.hasText(query.getModelId())) {
            w.eq("MODEL_ID", query.getModelId());
        }
        if (StringUtils.hasText(query.getStatus())) {
            w.eq("STATUS", query.getStatus());
        }
        w.orderByDesc("CREATE_TIME");
        IPage<ValidationTask> page = taskMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), w);
        return PageResult.of(page);
    }

    @Override
    public PageResult<ValidationResultVO> resultPage(ResultQuery query) {
        // 按「期次 + 报表」查看时，展示该报表全部启用规则（含已通过、未校验）；
        // 老的任务/批次维度查询仍按记录分组，保持兼容。
        if (StringUtils.hasText(query.getPeriod()) && !StringUtils.hasText(query.getTaskId())
                && !StringUtils.hasText(query.getBatchId())) {
            return resultPageByRules(query);
        }
        return resultPageByRecords(query);
    }

    /**
     * 按「报表 + 期次」展示全部规则：
     * - 命中有不通过记录的规则：校验状态 FAILED，条数为命中记录数；
     * - 报表本期已执行校验但该规则无命中：PASSED；
     * - 报表本期未执行校验：NOT_CHECKED。
     */
    private PageResult<ValidationResultVO> resultPageByRules(ResultQuery query) {
        String period = ReportPeriod.normalizePeriod(query.getPeriod());
        List<MetaLookupApi.ModelBrief> models;
        if (StringUtils.hasText(query.getModelId())) {
            MetaLookupApi.ModelBrief model = metaLookupApi.model(query.getModelId());
            models = model == null ? Collections.emptyList() : Collections.singletonList(model);
        } else {
            models = loadModels(query.getModuleId(), null);
        }
        models = models.stream()
                .filter(m -> m.getStatus() == null || m.getStatus() != 0)
                .sorted(Comparator.comparingInt((MetaLookupApi.ModelBrief m) -> m.getSortNo() == null ? 0 : m.getSortNo()))
                .collect(Collectors.toList());

        List<ValidationResultVO> all = new ArrayList<>();
        for (MetaLookupApi.ModelBrief model : models) {
            List<MetaLookupApi.RuleBrief> rules = loadRules(model.getModuleId(), model.getId());
            if (rules.isEmpty()) continue;
            Map<String, FailureGroup> failures = failureGroups(model.getId(), period);
            ValidationTask task = latestPeriodTask(model.getId(), period);
            boolean checked = task != null || !failures.isEmpty();
            String tableName;
            try {
                tableName = tableName(model);
            } catch (Exception e) {
                tableName = model.getTableName();
            }
            for (MetaLookupApi.RuleBrief rule : rules) {
                ValidationResultVO vo = new ValidationResultVO();
                vo.setModelId(model.getId());
                vo.setModelName(model.getModelName());
                vo.setTableName(tableName);
                vo.setPeriod(period);
                vo.setRuleCode(rule.getRuleCode());
                vo.setRuleName(rule.getRuleName());
                vo.setRuleLevel(levelOf(rule));
                vo.setFieldCode(rule.getTargetField());
                vo.setErrorLevel(normalizeLevel(rule.getErrorLevel()));
                vo.setErrorMsg(rule.getErrorMessage());
                vo.setSuggestion(rule.getRemark());
                vo.setRuleVersion(rule.getVersion());
                vo.setRunMode("PERIOD");
                vo.setTaskId(task == null ? null : task.getId());
                FailureGroup hit = failures.get(rule.getRuleCode());
                if (hit != null && hit.base != null) {
                    ValidationResult base = hit.base;
                    vo.setId(base.getId());
                    vo.setTaskId(StringUtils.hasText(base.getTaskId()) ? base.getTaskId() : vo.getTaskId());
                    vo.setErrorCount(hit.count);
                    vo.setValidationStatus("FAILED");
                    vo.setStatus(StringUtils.hasText(base.getStatus()) ? base.getStatus() : "OPEN");
                    if (StringUtils.hasText(base.getErrorLevel())) vo.setErrorLevel(base.getErrorLevel());
                    if (StringUtils.hasText(base.getErrorMsg())) vo.setErrorMsg(base.getErrorMsg());
                    if (StringUtils.hasText(base.getRuleName())) vo.setRuleName(base.getRuleName());
                    vo.setFieldCode(StringUtils.hasText(base.getFieldCode()) ? base.getFieldCode() : vo.getFieldCode());
                    vo.setRowNo(base.getRowNo());
                    vo.setCreateTime(base.getCreateTime());
                } else if (checked) {
                    vo.setValidationStatus("PASSED");
                    vo.setErrorCount(0);
                } else {
                    vo.setValidationStatus("NOT_CHECKED");
                    vo.setErrorCount(0);
                }
                // 过滤
                if (StringUtils.hasText(query.getLevel())
                        && !query.getLevel().equalsIgnoreCase(vo.getErrorLevel())) continue;
                if (StringUtils.hasText(query.getValidationStatus())
                        && !query.getValidationStatus().equalsIgnoreCase(vo.getValidationStatus())) continue;
                if (StringUtils.hasText(query.getStatus())) {
                    if (!"FAILED".equals(vo.getValidationStatus())
                            || !query.getStatus().equalsIgnoreCase(vo.getStatus())) continue;
                }
                all.add(vo);
            }
        }

        // 未通过 → 未校验 → 已通过
        all.sort(Comparator.comparingInt((ValidationResultVO v) -> statusOrder(v.getValidationStatus())));

        int pageSize = query.getPageSize() == null || query.getPageSize() <= 0 ? 20 : query.getPageSize();
        int pageNum = query.getPageNum() == null || query.getPageNum() <= 0 ? 1 : query.getPageNum();
        int from = Math.min((pageNum - 1) * pageSize, all.size());
        int to = Math.min(from + pageSize, all.size());
        Page<ValidationResultVO> voPage = new Page<>(pageNum, pageSize, all.size());
        voPage.setRecords(new ArrayList<>(all.subList(from, to)));
        return PageResult.of(voPage);
    }

    private int statusOrder(String validationStatus) {
        if ("FAILED".equals(validationStatus)) return 0;
        if ("NOT_CHECKED".equals(validationStatus)) return 1;
        return 2;
    }

    /** 某报表某期次是否已按 PERIOD 模式校验成功 */
    private ValidationTask latestPeriodTask(String modelId, String period) {
        List<ValidationTask> tasks = taskMapper.selectList(new QueryWrapper<ValidationTask>()
                .eq("MODEL_ID", modelId).eq("PERIOD", period).eq("RUN_MODE", "PERIOD")
                .eq("STATUS", "SUCCESS").orderByDesc("START_TIME").last("LIMIT 1"));
        return tasks == null || tasks.isEmpty() ? null : tasks.get(0);
    }

    /** 规则 → 代表性不通过记录 + 命中条数 */
    private Map<String, FailureGroup> failureGroups(String modelId, String period) {
        Map<String, FailureGroup> map = new LinkedHashMap<>();
        List<Map<String, Object>> groups = jdbcTemplate.queryForList(
                "SELECT RULE_CODE, COUNT(*) AS CNT, MIN(ID) AS RID FROM SYS_VALIDATION_RESULT "
                        + "WHERE DELETED = 0 AND MODEL_ID = ? AND PERIOD = ? AND RUN_MODE = 'PERIOD' "
                        + "GROUP BY RULE_CODE", modelId, period);
        List<String> ids = new ArrayList<>();
        for (Map<String, Object> g : groups) {
            Object rid = g.get("RID");
            if (rid == null) continue;
            String code = g.get("RULE_CODE") == null ? null : String.valueOf(g.get("RULE_CODE"));
            if (code == null) continue;
            ids.add(String.valueOf(rid));
            FailureGroup fg = new FailureGroup();
            Object cnt = g.get("CNT");
            fg.count = cnt instanceof Number ? ((Number) cnt).intValue() : 1;
            map.put(code, fg);
        }
        if (ids.isEmpty()) return map;
        for (ValidationResult r : resultMapper.selectBatchIds(ids)) {
            FailureGroup fg = r.getRuleCode() == null ? null : map.get(r.getRuleCode());
            if (fg != null) fg.base = r;
        }
        return map;
    }

    private static class FailureGroup {
        private ValidationResult base;
        private int count = 1;
    }

    private PageResult<ValidationResultVO> resultPageByRecords(ResultQuery query) {
        StringBuilder where = new StringBuilder(" DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(query.getTaskId())) {
            where.append(" AND TASK_ID = ? ");
            args.add(query.getTaskId());
        }
        if (StringUtils.hasText(query.getBatchId())) {
            where.append(" AND BATCH_ID = ? ");
            args.add(query.getBatchId());
        }
        if (StringUtils.hasText(query.getModuleId())) {
            where.append(" AND MODULE_ID = ? ");
            args.add(query.getModuleId());
        }
        if (StringUtils.hasText(query.getPeriod())) {
            where.append(" AND PERIOD = ? AND RUN_MODE = 'PERIOD' ");
            args.add(ReportPeriod.normalizePeriod(query.getPeriod()));
        }
        if (StringUtils.hasText(query.getModelId())) {
            where.append(" AND MODEL_ID = ? ");
            args.add(query.getModelId());
        }
        if (StringUtils.hasText(query.getDataId())) {
            where.append(" AND DATA_ID = ? ");
            args.add(query.getDataId());
        }
        if (StringUtils.hasText(query.getLevel())) {
            where.append(" AND ERROR_LEVEL = ? ");
            args.add(query.getLevel());
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND STATUS = ? ");
            args.add(query.getStatus());
        }

        // 同一条规则命中多行数据时会产生多条记录，列表按「任务 + 报表 + 期次 + 规则」合并，
        // 合并后的条数即为该规则校验不通过的记录条数。
        String groupSql = "SELECT MIN(ID) AS RID, COUNT(*) AS CNT FROM SYS_VALIDATION_RESULT WHERE "
                + where + " GROUP BY TASK_ID, MODEL_ID, PERIOD, RULE_CODE"
                + " ORDER BY MIN(ROW_NO), MIN(CREATE_TIME) DESC";
        List<Map<String, Object>> groups = jdbcTemplate.queryForList(groupSql, args.toArray());

        int pageSize = query.getPageSize() == null || query.getPageSize() <= 0 ? 20 : query.getPageSize();
        int pageNum = query.getPageNum() == null || query.getPageNum() <= 0 ? 1 : query.getPageNum();
        int from = Math.min((pageNum - 1) * pageSize, groups.size());
        int to = Math.min(from + pageSize, groups.size());
        List<Map<String, Object>> slice = groups.subList(from, to);

        Page<ValidationResultVO> voPage = new Page<>(pageNum, pageSize, groups.size());
        if (slice.isEmpty()) {
            voPage.setRecords(Collections.emptyList());
            return PageResult.of(voPage);
        }

        Map<String, Integer> counts = new LinkedHashMap<>();
        List<String> ids = new ArrayList<>();
        for (Map<String, Object> g : slice) {
            Object rid = g.get("RID");
            if (rid == null) continue;
            String id = String.valueOf(rid);
            ids.add(id);
            Object cnt = g.get("CNT");
            counts.put(id, cnt instanceof Number ? ((Number) cnt).intValue() : 1);
        }
        if (ids.isEmpty()) {
            voPage.setRecords(Collections.emptyList());
            return PageResult.of(voPage);
        }
        Map<String, ValidationResult> byId = resultMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(ValidationResult::getId, Function.identity(), (a, b) -> a));

        Set<String> batchIds = new HashSet<>();
        Set<String> modelIds = new HashSet<>();
        Set<String> ruleIds = new HashSet<>();
        for (String id : ids) {
            ValidationResult r = byId.get(id);
            if (r == null) continue;
            if (StringUtils.hasText(r.getBatchId())) batchIds.add(r.getBatchId());
            if (StringUtils.hasText(r.getModelId())) modelIds.add(r.getModelId());
            if (StringUtils.hasText(r.getRuleId())) ruleIds.add(r.getRuleId());
        }
        Map<String, ReportBatch> batches = batchIds.isEmpty() ? Collections.emptyMap()
                : batchMapper.selectBatchIds(batchIds).stream()
                    .collect(Collectors.toMap(ReportBatch::getId, Function.identity(), (a, b) -> a));
        Map<String, MetaLookupApi.ModelBrief> models = modelIds.isEmpty() ? Collections.emptyMap()
                : metaLookupApi.models(new ArrayList<>(modelIds));
        Map<String, MetaLookupApi.RuleBrief> rules = ruleIds.isEmpty() ? Collections.emptyMap()
                : metaLookupApi.rules(new ArrayList<>(ruleIds));

        List<ValidationResultVO> vos = new ArrayList<>();
        for (String id : ids) {
            ValidationResult r = byId.get(id);
            if (r == null) continue;
            ValidationResultVO v = new ValidationResultVO();
            org.springframework.beans.BeanUtils.copyProperties(r, v);
            ReportBatch batch = batches.get(r.getBatchId());
            v.setPeriod(StringUtils.hasText(r.getPeriod()) ? r.getPeriod()
                    : (batch == null ? null : batch.getPeriod()));
            MetaLookupApi.ModelBrief model = models.get(r.getModelId());
            v.setTableName(model == null ? null : model.getTableName());
            v.setModelName(model == null ? null : model.getModelName());
            MetaLookupApi.RuleBrief rule = rules.get(r.getRuleId());
            v.setRuleVersion(rule == null ? null : rule.getVersion());
            v.setErrorCount(counts.getOrDefault(id, 1));
            vos.add(v);
        }
        voPage.setRecords(vos);
        return PageResult.of(voPage);
    }

    @Override
    public void handle(String resultId, String status) {
        if (!StringUtils.hasText(resultId)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "校验结果ID不能为空");
        }
        if (!"FIXED".equals(status) && !"IGNORED".equals(status) && !"OPEN".equals(status)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "处理状态仅支持 FIXED/IGNORED/OPEN");
        }
        ValidationResult result = resultMapper.selectById(resultId);
        if (result == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "校验结果不存在");
        }
        LoginUser user = UserContext.get();
        // 同一条规则的全部不通过记录一起打标，保证明细与列表状态一致
        UpdateWrapper<ValidationResult> update = new UpdateWrapper<>();
        update.set("STATUS", status)
                .set("HANDLE_BY", user == null ? null : user.getRealName())
                .set("HANDLE_TIME", LocalDateTime.now())
                .eq("DELETED", 0);
        if (StringUtils.hasText(result.getRuleCode())) {
            update.eq("RULE_CODE", result.getRuleCode());
            if (StringUtils.hasText(result.getTaskId())) {
                update.eq("TASK_ID", result.getTaskId());
            } else {
                update.eq("MODEL_ID", result.getModelId());
                if (StringUtils.hasText(result.getPeriod())) {
                    update.eq("PERIOD", result.getPeriod());
                }
            }
        } else {
            update.eq("ID", result.getId());
        }
        resultMapper.update(null, update);
    }

    // ---------------- 按「报表 + 期次」校验（待办批量校验） ----------------

    @Override
    public List<PeriodValidationResult> runForPeriods(PeriodValidationRequest request) {
        if (request == null || !StringUtils.hasText(request.getPeriod())
                || request.getModelIds() == null || request.getModelIds().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择期次与报表");
        }
        String period = ReportPeriod.normalizePeriod(request.getPeriod());
        String dataDate = ReportPeriod.toDataDate(period);
        LoginUser user = UserContext.get();
        List<PeriodValidationResult> results = new ArrayList<>();

        for (String modelId : request.getModelIds()) {
            MetaLookupApi.ModelBrief model = metaLookupApi.model(modelId);
            PeriodValidationResult vr = new PeriodValidationResult();
            vr.setModelId(modelId);
            vr.setPeriod(period);
            vr.setModelName(model == null ? null : model.getModelName());
            if (model == null || model.getStatus() != null && model.getStatus() == 0) {
                vr.setStatus("FAILED");
                results.add(vr);
                continue;
            }

            String table = tableName(model);
            if (table == null) {
                vr.setStatus("FAILED");
                results.add(vr);
                continue;
            }

            // 每次校验先清理该报表该期旧的 PERIOD 校验结果（幂等）
            resultMapper.delete(new QueryWrapper<ValidationResult>()
                    .eq("MODEL_ID", modelId).eq("PERIOD", period)
                    .eq("RUN_MODE", "PERIOD").eq("DELETED", 0));

            ValidationTask task = new ValidationTask();
            task.setBatchId(null);
            task.setModuleId(model.getModuleId());
            task.setModelId(modelId);
            task.setPeriod(period);
            task.setRunMode("PERIOD");
            task.setStatus("RUNNING");
            task.setStartTime(LocalDateTime.now());
            task.setOperatorId(user == null ? null : user.getUserId());
            task.setOperatorName(user == null ? null : user.getRealName());
            taskMapper.insert(task);

            RunStat stat = new RunStat();
            long begin = System.currentTimeMillis();
            List<Object[]> buffer = new ArrayList<>();
            try {
                executeModelForPeriod(task, model, table, dataDate, period, stat, buffer);
                flushPeriod(buffer);
                task.setStatus("SUCCESS");
            } catch (Exception e) {
                log.error("期次校验失败 modelId={} period={}", modelId, period, e);
                task.setStatus("FAILED");
                stat.summary = truncate("执行失败：" + e.getMessage(), 2000);
            }
            flushPeriod(buffer);
            task.setTotalCount(stat.rows);
            task.setCheckCount(stat.checks);
            task.setErrorCount(stat.errors);
            task.setWarnCount(stat.warns);
            task.setInfoCount(stat.infos);
            task.setEndTime(LocalDateTime.now());
            task.setCostMs(System.currentTimeMillis() - begin);
            task.setMessage(stat.summary == null
                    ? String.format("扫描 %d 行，判定 %d 次，错误 %d / 警告 %d", stat.rows, stat.checks, stat.errors, stat.warns)
                    : stat.summary);
            taskMapper.updateById(task);

            vr.setTaskId(task.getId());
            vr.setErrorCount(stat.errors);
            vr.setWarnCount(stat.warns);
            vr.setEndTime(task.getEndTime());
            // ERROR + WARN 均判定为未通过
            vr.setStatus(stat.errors + stat.warns > 0 ? "FAILED" : "PASSED");
            results.add(vr);

            // 同步生成记录校验状态
            SysReportGeneration gen = generationMapper.selectOne(new QueryWrapper<SysReportGeneration>()
                    .eq("MODEL_ID", modelId).eq("PERIOD", period).eq("DELETED", 0).last("LIMIT 1"));
            if (gen != null) {
                gen.setValidationStatus(vr.getStatus());
                generationMapper.updateById(gen);
            }
        }
        return results;
    }

    @Override
    public List<ValidationResult> periodFailures(String modelId, String period) {
        if (!StringUtils.hasText(modelId) || !StringUtils.hasText(period)) {
            return Collections.emptyList();
        }
        String p = ReportPeriod.normalizePeriod(period);
        return resultMapper.selectList(new QueryWrapper<ValidationResult>()
                .eq("MODEL_ID", modelId).eq("PERIOD", p).eq("DELETED", 0)
                .in("ERROR_LEVEL", "ERROR", "WARN")
                .orderByAsc("ROW_NO").orderByAsc("CREATE_TIME"));
    }

    /**
     * 校验不通过明细：规则表达式描述的是「不通过」条件，
     * 因此可按 DATA_ID 精确定位到业务表中所有命中该规则的数据行。
     */
    @Override
    public ValidationFailureVO validationFailures(String resultId) {
        if (!StringUtils.hasText(resultId)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "校验结果ID不能为空");
        }
        ValidationResult base = resultMapper.selectById(resultId);
        if (base == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "校验结果不存在");
        }
        MetaLookupApi.ModelBrief model = StringUtils.hasText(base.getModelId()) ? metaLookupApi.model(base.getModelId()) : null;
        String period = StringUtils.hasText(base.getPeriod()) ? base.getPeriod() : null;
        String dataDate = null;
        if (period != null) {
            try {
                dataDate = ReportPeriod.toDataDate(period);
            } catch (Exception ignore) {
                dataDate = null;
            }
        }

        ValidationFailureVO vo = new ValidationFailureVO();
        vo.setResultId(base.getId());
        vo.setModelId(base.getModelId());
        vo.setModelName(model == null ? null : model.getModelName());
        vo.setTableName(model == null ? null : model.getTableName());
        vo.setPeriod(period);
        vo.setDataDate(dataDate);
        vo.setRuleCode(base.getRuleCode());
        vo.setRuleName(base.getRuleName());
        vo.setRuleLevel(base.getRuleLevel());
        vo.setErrorLevel(base.getErrorLevel());
        vo.setErrorMsg(base.getErrorMsg());
        vo.setSuggestion(base.getSuggestion());
        vo.setFieldCode(base.getFieldCode());
        vo.setValidationStatus("FAILED");
        LoginUser current = UserContext.get();
        if (model != null && current != null) {
            vo.setCanEdit(current.isSuperAdmin() || modelPermissionService.has(
                    current.getUserId(), model.getId(), ModelPermissionChecker.ACTION_FILL));
        }
        if (StringUtils.hasText(base.getRuleId())) {
            MetaLookupApi.RuleBrief rule = metaLookupApi.rule(base.getRuleId());
            if (rule != null) {
                vo.setRuleVersion(rule.getVersion());
            }
        }

        List<ValidationResult> fails = ruleFailureRecords(base);
        vo.setTotal((long) fails.size());
        if (model == null) {
            vo.setMessage("校验结果未关联报表模型，无法展示不通过记录");
            return vo;
        }
        String table = tableName(model);
        if (table == null) {
            vo.setMessage("报表模型未配置物理表名，无法展示不通过记录");
            return vo;
        }

        // 表头：行号 + 模型业务字段
        List<MetaLookupApi.FieldBrief> fields = metaLookupApi.enabledFieldsOfModel(model.getId());
        List<String> codes = new ArrayList<>();
        vo.getColumns().add(new ValidationFailureVO.Column("_ROW_NO", "行号", "INT"));
        for (MetaLookupApi.FieldBrief field : fields) {
            if (field.getFieldCode() == null) continue;
            String code = field.getFieldCode().toUpperCase();
            if (!SAFE_IDENT.matcher(code).matches() || codes.contains(code)) continue;
            codes.add(code);
            vo.getColumns().add(new ValidationFailureVO.Column(code, field.getFieldName(), field.getDataType()));
        }

        // 仅行级问题可定位到具体数据行；表级/跨期规则只有聚合判定结果
        Map<String, Integer> rowNoById = new LinkedHashMap<>();
        for (ValidationResult r : fails) {
            if (StringUtils.hasText(r.getDataId())) {
                rowNoById.putIfAbsent(r.getDataId(), r.getRowNo());
            }
        }
        if (rowNoById.isEmpty()) {
            vo.setMessage("该规则为表级/跨期规则，无单行记录明细");
            return vo;
        }

        JdbcTemplate jdbc = jdbcOf(model);
        List<String> ids = new ArrayList<>(rowNoById.keySet());
        Map<String, Map<String, Object>> dataRows = new LinkedHashMap<>();
        try {
            for (int i = 0; i < ids.size(); i += 200) {
                List<String> chunk = ids.subList(i, Math.min(i + 200, ids.size()));
                StringBuilder in = new StringBuilder();
                List<Object> args = new ArrayList<>();
                for (String id : chunk) {
                    if (in.length() > 0) in.append(",");
                    in.append("?");
                    args.add(id);
                }
                String sql = "SELECT * FROM " + table + " WHERE ID IN (" + in + ") AND DELETED = 0";
                if (dataDate != null) {
                    sql += " AND LOAD_DT = ?";
                    args.add(dataDate);
                }
                jdbc.query(sql, (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (String code : codes) {
                        Object value;
                        try {
                            value = rs.getObject(code);
                        } catch (Exception ignore) {
                            value = null;
                        }
                        row.put(code, value);
                    }
                    Object id;
                    try {
                        id = rs.getObject("ID");
                    } catch (Exception ignore) {
                        id = null;
                    }
                    if (id != null) {
                        row.put("_ROW_ID", String.valueOf(id));
                        dataRows.put(String.valueOf(id), row);
                    }
                }, args.toArray());
            }
        } catch (org.springframework.dao.DataAccessException e) {
            log.warn("校验不通过明细查询失败（业务库不可达）：model={}, period={}, err={}",
                    base.getModelId(), period, e.getMessage());
            vo.setOffline(true);
            vo.setTotal((long) fails.size());
            vo.setRows(new ArrayList<>());
            vo.setMessage("业务库（GBase）未连通，暂时无法查看不通过记录明细，请稍后重试");
            return vo;
        }

        for (Map.Entry<String, Integer> e : rowNoById.entrySet()) {
            Map<String, Object> row = dataRows.get(e.getKey());
            if (row == null) continue;
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("_ROW_ID", e.getKey());
            out.put("_ROW_NO", e.getValue());
            for (String code : codes) {
                out.put(code, row.get(code));
            }
            vo.addRow(out);
        }
        if (vo.getRows().isEmpty()) {
            vo.setMessage("不通过记录在业务表中已不存在（可能已删除或重新生成）");
        }
        return vo;
    }

    @Override
    public ExportFile exportFailures(String resultId) {
        ValidationFailureVO vo = validationFailures(resultId);
        if (vo.isOffline()) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, vo.getMessage());
        }
        if (vo.getRows() == null || vo.getRows().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR,
                    StringUtils.hasText(vo.getMessage()) ? vo.getMessage() : "当前规则没有可下载的不通过记录");
        }
        List<String> headers = new ArrayList<>();
        List<String> codes = new ArrayList<>();
        for (ValidationFailureVO.Column c : vo.getColumns()) {
            headers.add(StringUtils.hasText(c.getName()) ? c.getName() : c.getCode());
            codes.add(c.getCode());
        }
        List<List<Object>> rows = new ArrayList<>();
        for (Map<String, Object> row : vo.getRows()) {
            List<Object> line = new ArrayList<>();
            for (String code : codes) {
                line.add(row.get(code));
            }
            rows.add(line);
        }
        byte[] content = XlsxWriter.write(
                StringUtils.hasText(vo.getRuleCode()) ? vo.getRuleCode() : "校验不通过明细", headers, rows);
        String fileName = (StringUtils.hasText(vo.getModelName()) ? vo.getModelName() : "报表")
                + (StringUtils.hasText(vo.getPeriod()) ? "_" + vo.getPeriod() : "")
                + (StringUtils.hasText(vo.getRuleCode()) ? "_" + vo.getRuleCode() : "")
                + "_校验不通过明细.xlsx";
        fileName = fileName.replaceAll("[\\\\/:*?\"<>|\\s]", "_");
        return new ExportFile(fileName, XLSX_TYPE, content);
    }

    /** 同一规则本次校验命中的全部记录 */
    private List<ValidationResult> ruleFailureRecords(ValidationResult base) {
        QueryWrapper<ValidationResult> w = new QueryWrapper<ValidationResult>().eq("DELETED", 0);
        if (StringUtils.hasText(base.getRuleCode())) {
            w.eq("RULE_CODE", base.getRuleCode());
        } else if (StringUtils.hasText(base.getRuleId())) {
            w.eq("RULE_ID", base.getRuleId());
        }
        if (StringUtils.hasText(base.getTaskId())) {
            w.eq("TASK_ID", base.getTaskId());
        } else if (StringUtils.hasText(base.getPeriod())) {
            w.eq("MODEL_ID", base.getModelId()).eq("PERIOD", base.getPeriod());
        } else if (StringUtils.hasText(base.getModelId())) {
            w.eq("MODEL_ID", base.getModelId());
        }
        w.orderByAsc("ROW_NO").orderByAsc("CREATE_TIME");
        return resultMapper.selectList(w);
    }

    @Override
    public List<String> periods(String moduleId) {
        if (!StringUtils.hasText(moduleId)) return Collections.emptyList();
        List<SysReportGeneration> rows = generationMapper.selectList(
                new QueryWrapper<SysReportGeneration>().select("PERIOD")
                        .eq("MODULE_ID", moduleId).eq("DELETED", 0));
        return rows.stream()
                .map(SysReportGeneration::getPeriod)
                .filter(StringUtils::hasText)
                .distinct()
                .sorted(Collections.reverseOrder())
                .collect(Collectors.toList());
    }

    /** 单张报表按期次执行全部启用规则（LOAD_DT 取数，不依赖批次） */
    private void executeModelForPeriod(ValidationTask task, MetaLookupApi.ModelBrief model, String table, String dataDate,
                                       String period, RunStat stat, List<Object[]> buffer) {
        JdbcTemplate jdbc = jdbcOf(model);
        List<MetaLookupApi.FieldBrief> fields = metaLookupApi.enabledFieldsOfModel(model.getId());
        List<String> codes = fields.stream()
                .map(f -> f.getFieldCode() == null ? null : f.getFieldCode().toUpperCase())
                .filter(c -> c != null && SAFE_IDENT.matcher(c).matches())
                .distinct().collect(Collectors.toList());
        if (codes.isEmpty()) return;

        List<MetaLookupApi.RuleBrief> rules = loadRules(model.getModuleId(), model.getId());
        List<MetaLookupApi.RuleBrief> rowRules = new ArrayList<>();
        List<MetaLookupApi.RuleBrief> tableRules = new ArrayList<>();
        for (MetaLookupApi.RuleBrief rule : rules) {
            String level = levelOf(rule);
            if ("FIELD".equals(level) || "ROW".equals(level)) rowRules.add(rule);
            else tableRules.add(rule);
        }

        // 行级：字段级 + 行内逻辑
        if (!rowRules.isEmpty()) {
            List<String> resolvedExpressions = new ArrayList<>();
            List<String> expressionErrors = new ArrayList<>();
            for (MetaLookupApi.RuleBrief rule : rowRules) {
                try {
                    resolvedExpressions.add(resolveExpression(rule));
                    expressionErrors.add(null);
                } catch (ExpressionEvaluator.ExpressionException e) {
                    resolvedExpressions.add(null);
                    expressionErrors.add(e.getMessage());
                }
            }
            int offset = 0;
            int modelRow = 0;
            while (true) {
                List<Map<String, Object>> rows = fetchRowsByDate(table, dataDate, offset, jdbc);
                if (rows.isEmpty()) break;
                for (Map<String, Object> row : rows) {
                    stat.rows++;
                    modelRow++;
                    Map<String, Object> vars = rowVars(codes, row);
                    Object idObj = row.get("ID");
                    String dataId = idObj == null ? null : String.valueOf(idObj);
                    for (int i = 0; i < rowRules.size(); i++) {
                        MetaLookupApi.RuleBrief rule = rowRules.get(i);
                        stat.checks++;
                        String resolveError = expressionErrors.get(i);
                        if (resolveError != null) {
                            addPeriodIssue(buffer, stat, task, model, dataId, modelRow, rule,
                                    levelOf(rule), rule.getTargetField(), null, period);
                            continue;
                        }
                        try {
                            // 规则口径：满足规则表达式即判定为「校验不通过」
                            if (ExpressionEvaluator.test(resolvedExpressions.get(i), vars)) {
                                String field = rule.getTargetField();
                                Object value = field == null ? null : row.get(field.toUpperCase());
                                addPeriodIssue(buffer, stat, task, model, dataId, modelRow, rule,
                                        levelOf(rule), field, value, period);
                            }
                        } catch (ExpressionEvaluator.ExpressionException e) {
                            addPeriodIssue(buffer, stat, task, model, dataId, modelRow, rule,
                                    levelOf(rule), rule.getTargetField(), null, period);
                        }
                    }
                }
                if (rows.size() < FETCH_SIZE) break;
                offset += FETCH_SIZE;
                if (stat.rows >= MAX_ROWS) { stat.truncated = true; break; }
            }
        }

        // 表级：表间勾稽 + 跨期衔接（跨期用上一期 LOAD_DT）
        for (MetaLookupApi.RuleBrief rule : tableRules) {
            String level = levelOf(rule);
            try {
                if ("MODULE".equals(level) || "CROSS_MODULE".equals(level)) {
                    addPeriodIssue(buffer, stat, task, model, null, null, rule, "MODULE",
                            rule.getTargetField(), null, period);
                    continue;
                }
                String prevDate = null;
                if ("PERIOD".equals(level)) {
                    prevDate = previousDataDate(model.getModuleId(), dataDate);
                    if (prevDate == null) continue;
                }
                String expression = resolveAggregatesByDate(rule.getExpression(), dataDate, prevDate,
                        table, codes, jdbc);
                stat.checks++;
                // 规则口径：满足规则表达式即判定为「校验不通过」
                if (ExpressionEvaluator.test(expression, Collections.emptyMap())) {
                    addPeriodIssue(buffer, stat, task, model, null, null, rule, level,
                            rule.getTargetField(), null, period);
                }
            } catch (ExpressionEvaluator.ExpressionException e) {
                addPeriodIssue(buffer, stat, task, model, null, null, rule, level,
                        rule.getTargetField(), null, period);
            }
        }
    }

    private void addPeriodIssue(List<Object[]> buffer, RunStat stat, ValidationTask task, MetaLookupApi.ModelBrief model,
                                String dataId, Integer rowNo, MetaLookupApi.RuleBrief rule, String ruleLevel,
                                String fieldCode, Object fieldValue, String period) {
        String message = StringUtils.hasText(rule.getErrorMessage())
                ? rule.getErrorMessage() : ("规则 " + rule.getRuleCode() + " 未通过");
        String level = normalizeLevel(rule.getErrorLevel());
        if ("ERROR".equals(level)) stat.errors++;
        else if ("WARN".equals(level)) stat.warns++;
        else stat.infos++;
        buffer.add(new Object[]{
                UUID.randomUUID().toString().replace("-", ""),
                task.getId(), null, model.getModuleId(), model.getId(), dataId, rowNo,
                rule.getId(), rule.getRuleCode(), truncate(rule.getRuleName(), 200), ruleLevel,
                fieldCode, truncate(fieldValue == null ? null : String.valueOf(fieldValue), 500),
                level, truncate(message, 1000), truncate(rule.getRemark(), 500),
                "PERIOD", "OPEN", period, LocalDateTime.now()
        });
        if (buffer.size() >= FLUSH_SIZE) flushPeriod(buffer);
    }

    private void flushPeriod(List<Object[]> buffer) {
        if (buffer.isEmpty()) return;
        jdbcTemplate.batchUpdate(SQL_INSERT_PERIOD_RESULT, buffer);
        buffer.clear();
    }

    private List<Map<String, Object>> fetchRowsByDate(String table, String dataDate, int offset, JdbcTemplate jdbc) {
        String sql = "SELECT * FROM " + table + " WHERE LOAD_DT = ? AND DELETED = 0 ORDER BY ID LIMIT "
                + FETCH_SIZE + " OFFSET " + offset;
        return jdbc.query(sql, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                row.put(md.getColumnLabel(i).toUpperCase(), rs.getObject(i));
            }
            return row;
        }, dataDate);
    }

    /** 上一期数据日期：同模块 SYS_REPORT_GENERATION 中小于当期的最近一期 */
    private String previousDataDate(String moduleId, String dataDate) {
        String period = dataDate.replace("-", "");
        List<Object> dates = jdbcTemplate.queryForList(
                "SELECT DISTINCT PERIOD FROM SYS_REPORT_GENERATION WHERE MODULE_ID = ? AND PERIOD < ? AND DELETED = 0 ORDER BY PERIOD DESC",
                Object.class, moduleId, period);
        if (dates == null || dates.isEmpty()) return null;
        String p = String.valueOf(dates.get(0));
        return p.length() == 8 ? p.substring(0, 4) + "-" + p.substring(4, 6) + "-" + p.substring(6, 8) : null;
    }

    /** 表间/跨期规则：把 SUM(FIELD) 等预替换为按 LOAD_DT 的具体数值 */
    private String resolveAggregatesByDate(String expression, String dataDate, String prevDate,
                                           String table, List<String> fields, JdbcTemplate jdbc) {
        if (!StringUtils.hasText(expression)) {
            throw new ExpressionEvaluator.ExpressionException("规则表达式为空");
        }
        Matcher m = AGG.matcher(expression);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String prefix = m.group(1) == null ? "" : m.group(1).toUpperCase();
            String func = m.group(2).toUpperCase();
            String field = m.group(3);
            String targetDate = "PREV_".equals(prefix) ? prevDate : dataDate;
            String replacement;
            if (targetDate == null) replacement = "NULL";
            else {
                BigDecimal value = aggregateByDate(targetDate, table, func, field, fields, jdbc);
                replacement = value == null ? "NULL" : value.toPlainString();
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private BigDecimal aggregateByDate(String dataDate, String table, String func, String field,
                                       List<String> fields, JdbcTemplate jdbc) {
        String column;
        if ("*".equals(field)) {
            if (!"COUNT".equals(func)) throw new ExpressionEvaluator.ExpressionException("仅 COUNT 支持 * 参数");
            column = "*";
        } else {
            column = field.toUpperCase();
            if (!fields.contains(column)) throw new ExpressionEvaluator.ExpressionException("聚合字段不存在：" + field);
        }
        String sql = "SELECT " + func + "(" + column + ") FROM " + table + " WHERE LOAD_DT = ? AND DELETED = 0";
        BigDecimal value = jdbc.query(sql, rs -> {
            if (!rs.next()) return null;
            Object v = rs.getObject(1);
            return v == null ? null : new BigDecimal(v.toString());
        }, dataDate);
        if (value == null && ("SUM".equals(func) || "COUNT".equals(func))) return BigDecimal.ZERO;
        return value;
    }

    @Override
    public List<ValidationGateway.ValidationIssue> validateForSubmit(String batchId, String modelId) {
        ValidationRunRequest request = new ValidationRunRequest();
        request.setBatchId(batchId);
        request.setModelId(modelId);
        ValidationTask task = runInternal(request, "SUBMIT");
        if ("FAILED".equals(task.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "校验执行失败：" + task.getMessage());
        }
        List<ValidationResult> errors = resultMapper.selectList(new QueryWrapper<ValidationResult>()
                .eq("TASK_ID", task.getId()).eq("ERROR_LEVEL", "ERROR").eq("DELETED", 0)
                .orderByAsc("ROW_NO"));
        // 行级错误优先展示，表级/跨期问题排后
        errors.sort((a, b) -> {
            if (a.getRowNo() == null && b.getRowNo() == null) {
                return 0;
            }
            if (a.getRowNo() == null) {
                return 1;
            }
            if (b.getRowNo() == null) {
                return -1;
            }
            return a.getRowNo().compareTo(b.getRowNo());
        });
        List<ValidationGateway.ValidationIssue> issues = new ArrayList<>();
        for (ValidationResult r : errors) {
            String prefix = r.getRowNo() == null ? "" : ("第 " + r.getRowNo() + " 行 ");
            issues.add(new ValidationGateway.ValidationIssue(r.getDataId(), r.getFieldCode(), "ERROR",
                    prefix + r.getErrorMsg()));
            if (issues.size() >= 20) {
                break;
            }
        }
        // 同步批次差错数量，便于列表直接看出问题规模
        if (batchId != null) {
            ReportBatch update = new ReportBatch();
            update.setId(batchId);
            update.setErrorCount(task.getErrorCount());
            update.setWarningCount(task.getWarnCount());
            batchMapper.updateById(update);
        }
        return issues;
    }

    // ---------------- 内部工具 ----------------

    private static class RunStat {
        private int rows;
        private int checks;
        private int errors;
        private int warns;
        private int infos;
        private boolean truncated;
        private String summary;
    }

    private List<MetaLookupApi.ModelBrief> loadModels(String moduleId, String onlyModelId) {
        if (!StringUtils.hasText(moduleId)) {
            return Collections.emptyList();
        }
        if (StringUtils.hasText(onlyModelId)) {
            MetaLookupApi.ModelBrief model = metaLookupApi.model(onlyModelId);
            if (model == null || !moduleId.equals(model.getModuleId())
                    || (model.getStatus() != null && model.getStatus() == 0)) {
                return Collections.emptyList();
            }
            return Collections.singletonList(model);
        }
        return metaLookupApi.modelsOfModule(moduleId);
    }

    private List<MetaLookupApi.RuleBrief> loadRules(String moduleId, String modelId) {
        return metaLookupApi.rulesOfModule(moduleId, modelId);
    }

    private String tableName(MetaLookupApi.ModelBrief model) {
        String table = model.getTableName();
        if (!StringUtils.hasText(table)) {
            return null;
        }
        if (!SAFE_IDENT.matcher(table).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "数据模型表名非法：" + table);
        }
        String base = table.toUpperCase();
        // GBASE 模型校验 REPORT 表（_R）
        return "GBASE".equalsIgnoreCase(model.getDataLayer()) ? TableNaming.reportTable(base) : base;
    }

    private JdbcTemplate jdbcOf(MetaLookupApi.ModelBrief model) {
        return "GBASE".equalsIgnoreCase(model.getDataLayer()) ? gbaseJdbcTemplate : jdbcTemplate;
    }

    private List<Map<String, Object>> fetchRows(String table, String batchId, int offset, JdbcTemplate jdbc) {
        String sql = "SELECT * FROM " + table + " WHERE BATCH_ID = ? AND DELETED = 0 ORDER BY CREATE_TIME, ID LIMIT " + FETCH_SIZE + " OFFSET " + offset;
        return jdbc.query(sql, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                row.put(md.getColumnLabel(i).toUpperCase(), rs.getObject(i));
            }
            return row;
        }, batchId);
    }

    private Map<String, Object> fetchRow(String table, String batchId, String dataId, JdbcTemplate jdbc) {
        String sql = "SELECT * FROM " + table + " WHERE BATCH_ID = ? AND ID = ? AND DELETED = 0";
        List<Map<String, Object>> rows = jdbc.query(sql, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                row.put(md.getColumnLabel(i).toUpperCase(), rs.getObject(i));
            }
            return row;
        }, batchId, dataId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> rowVars(List<String> codes, Map<String, Object> row) {
        Map<String, Object> vars = new HashMap<>(Math.max(16, codes.size() * 2));
        for (String code : codes) {
            vars.put(code, row.get(code));
        }
        return vars;
    }

    private String levelOf(MetaLookupApi.RuleBrief rule) {
        String level = rule.getRuleLevel() == null ? "FIELD" : rule.getRuleLevel().trim().toUpperCase();
        switch (level) {
            case "FIELD":
            case "ROW":
            case "TABLE":
            case "PERIOD":
            case "CROSS_PERIOD":
            case "MODULE":
            case "CROSS_MODULE":
                break;
            default:
                level = "FIELD";
                break;
        }
        return "CROSS_PERIOD".equals(level) ? "PERIOD" : "CROSS_MODULE".equals(level) ? "MODULE" : level;
    }

    private String normalizeLevel(String errorLevel) {
        String level = errorLevel == null ? "ERROR" : errorLevel.trim().toUpperCase();
        if (!"ERROR".equals(level) && !"WARN".equals(level) && !"INFO".equals(level)) {
            level = "ERROR";
        }
        return level;
    }

    /** 字段级规则支持 ">= 0" 这类简写，自动补上目标字段 */
    private String resolveExpression(MetaLookupApi.RuleBrief rule) {
        String expression = rule.getExpression();
        if (!StringUtils.hasText(expression)) {
            throw new ExpressionEvaluator.ExpressionException("规则表达式为空");
        }
        expression = expression.trim();
        if ("FIELD".equals(levelOf(rule)) && StringUtils.hasText(rule.getTargetField())) {
            Matcher m = SHORTHAND.matcher(expression);
            if (m.matches()) {
                String field = rule.getTargetField().trim().toUpperCase();
                if (!SAFE_IDENT.matcher(field).matches()) {
                    throw new ExpressionEvaluator.ExpressionException("目标字段非法：" + rule.getTargetField());
                }
                return field + " " + m.group(1) + " (" + m.group(2) + ")";
            }
        }
        return expression;
    }

    /** 表间/跨期规则：把 SUM(FIELD) 等聚合函数预替换为具体数值 */
    private String resolveAggregates(String expression, String batchId, String prevBatchId, String table, List<String> fields, JdbcTemplate jdbc) {
        if (!StringUtils.hasText(expression)) {
            throw new ExpressionEvaluator.ExpressionException("规则表达式为空");
        }
        Matcher m = AGG.matcher(expression);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String prefix = m.group(1) == null ? "" : m.group(1).toUpperCase();
            String func = m.group(2).toUpperCase();
            String field = m.group(3);
            String targetBatch = "PREV_".equals(prefix) ? prevBatchId : batchId;
            String replacement;
            if (targetBatch == null) {
                replacement = "NULL";
            } else {
                BigDecimal value = aggregate(targetBatch, table, func, field, fields, jdbc);
                replacement = value == null ? "NULL" : value.toPlainString();
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private BigDecimal aggregate(String batchId, String table, String func, String field, List<String> fields, JdbcTemplate jdbc) {
        String column;
        if ("*".equals(field)) {
            if (!"COUNT".equals(func)) {
                throw new ExpressionEvaluator.ExpressionException("仅 COUNT 支持 * 参数");
            }
            column = "*";
        } else {
            column = field.toUpperCase();
            if (!fields.contains(column)) {
                throw new ExpressionEvaluator.ExpressionException("聚合字段不存在：" + field);
            }
        }
        String sql = "SELECT " + func + "(" + column + ") FROM " + table + " WHERE BATCH_ID = ? AND DELETED = 0";
        BigDecimal value = jdbc.query(sql, rs -> {
            if (!rs.next()) {
                return null;
            }
            Object v = rs.getObject(1);
            return v == null ? null : new BigDecimal(v.toString());
        }, batchId);
        // 空批次时 SUM/COUNT 返回 NULL，按 0 处理，避免空表误判
        if (value == null && ("SUM".equals(func) || "COUNT".equals(func))) {
            return BigDecimal.ZERO;
        }
        return value;
    }

    private String previousBatchId(ReportBatch batch) {
        if (!StringUtils.hasText(batch.getPeriod())) {
            return null;
        }
        List<ReportBatch> previous = batchMapper.selectList(new QueryWrapper<ReportBatch>()
                .eq("MODULE_ID", batch.getModuleId()).eq("DELETED", 0)
                .lt("PERIOD", batch.getPeriod())
                .orderByDesc("PERIOD"));
        return previous.isEmpty() ? null : previous.get(0).getId();
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
