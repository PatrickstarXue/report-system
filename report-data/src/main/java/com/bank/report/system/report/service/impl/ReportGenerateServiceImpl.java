package com.bank.report.system.report.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.system.metadata.util.TableNaming;
import com.bank.report.common.api.auth.ModelPermissionChecker;
import com.bank.report.system.report.dto.ReportGenerateItem;
import com.bank.report.system.report.dto.ReportGenerateRunResult;
import com.bank.report.system.report.entity.SysReportGeneration;
import com.bank.report.system.report.mapper.SysReportGenerationMapper;
import com.bank.report.system.report.service.ReportGenerateService;
import com.bank.report.system.report.service.ReportLoadService;
import com.bank.report.system.report.util.ReportPeriod;
import com.bank.report.system.workflow.service.ReportGenerationTodoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class ReportGenerateServiceImpl implements ReportGenerateService {

    private static final Logger log = LoggerFactory.getLogger(ReportGenerateServiceImpl.class);

    private static final String NOT_RUN = "NOT_RUN";
    private static final String RUNNING = "RUNNING";
    private static final String COMPLETED = "COMPLETED";
    private static final String FAILED = "FAILED";
    private static final int TIMEOUT_MINUTES = 10;
    private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,62}$");

    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private SysReportGenerationMapper generationMapper;
    @Autowired private ReportLoadService loadService;
    @Autowired private ReportGenerationTodoService todoService;
    @Autowired private ModelPermissionChecker modelPermissionService;
    @Autowired private com.bank.report.system.message.service.MessageService messageService;
    @Autowired
    @Qualifier("gbaseJdbcTemplate")
    private JdbcTemplate gbaseJdbcTemplate;

    @Override
    public List<ReportGenerateItem> list(String moduleId, String period) {
        if (!StringUtils.hasText(moduleId)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请先从总地图选择报送模块");
        }
        period = ReportPeriod.normalizePeriod(period);
        MetaLookupApi.ModuleBrief module = requireModule(moduleId);
        ReportPeriod.assertPeriodAllowed(period, module.getReportCycle(), isAdmin());
        String dataDate = ReportPeriod.toDataDate(period);

        List<MetaLookupApi.ModelBrief> models = metaLookupApi.gbaseModelsOfModule(moduleId);

        List<SysReportGeneration> history = generationMapper.selectList(new QueryWrapper<SysReportGeneration>()
                .eq("MODULE_ID", moduleId)
                .eq("PERIOD", period));
        Map<String, SysReportGeneration> byModel = new HashMap<>();
        for (SysReportGeneration g : history) {
            normalizeTimeout(g);
            byModel.put(g.getModelId(), g);
        }

        List<ReportGenerateItem> items = new ArrayList<>();
        for (MetaLookupApi.ModelBrief model : models) {
            // 生成页只显示当前用户拥有 GENERATE 表级权限的模型（超管放行）
            if (!modelPermissionService.hasCurrent(model.getId(), ModelPermissionChecker.ACTION_GENERATE)) continue;
            int checked = countExistingRows(model, dataDate);
            boolean dataUnknown = checked < 0;
            int existing = dataUnknown ? 0 : checked;
            SysReportGeneration gen = byModel.get(model.getId());
            ReportGenerateItem item = new ReportGenerateItem();
            item.setModelId(model.getId());
            item.setModelCode(model.getModelCode());
            item.setModelName(model.getModelName());
            item.setTableName(TableNaming.reportTable(model.getTableName()));
            item.setProcName(TableNaming.processProcedure(model.getTableName()));
            item.setSortNo(model.getSortNo());
            item.setPeriod(period);
            item.setDataDate(dataDate);
            item.setHasData(existing > 0);
            item.setTodoPending(todoService.existsPending(model.getId(), period));
            item.setTodoHandled(todoService.existsHandled(model.getId(), period));

            String status = gen == null ? NOT_RUN : gen.getStatus();
            String message = gen == null ? null : gen.getMessage();
            Integer rowCount = gen == null || gen.getRowCount() == null ? existing : gen.getRowCount();
            // 兼容历史数据：GBase 当期已有数据但没有状态记录时，按「已完成」展示
            if (gen == null && existing > 0) {
                status = COMPLETED;
                message = "检测到当期已有数据";
            }
            item.setStatus(status);
            item.setStatusName(statusName(status));
            item.setRowCount(rowCount);
            item.setMessage(dataUnknown ? appendMessage(message, "GBase 未连通，无法检测当期数据")
                    : message);
            if (gen != null) {
                item.setStartTime(gen.getStartTime());
                item.setEndTime(gen.getEndTime());
            }
            items.add(item);
        }
        return items;
    }

    @Override
    public List<ReportGenerateRunResult> run(String moduleId, List<String> modelIds, String period,
                                             boolean confirm, boolean createTodo) {
        if (!StringUtils.hasText(moduleId)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请先从总地图选择报送模块");
        }
        if (modelIds == null || modelIds.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请至少选择一张报表");
        }
        period = ReportPeriod.normalizePeriod(period);
        MetaLookupApi.ModuleBrief module = requireModule(moduleId);
        ReportPeriod.assertPeriodAllowed(period, module.getReportCycle(), isAdmin());
        String dataDate = ReportPeriod.toDataDate(period);

        // 去重并保持选择顺序，同时校验每张表的生成权限
        List<MetaLookupApi.ModelBrief> models = new ArrayList<>();
        for (String id : new LinkedHashSet<>(modelIds)) {
            MetaLookupApi.ModelBrief model = requireModel(moduleId, id);
            if (!modelPermissionService.hasCurrent(model.getId(), ModelPermissionChecker.ACTION_GENERATE)) {
                throw new BusinessException(ResultCode.FORBIDDEN,
                        "您没有「" + model.getModelName() + "」的生成权限，请联系管理员授权");
            }
            models.add(model);
        }

        // 预检：任何一张报表已有数据且未确认、或正在执行，直接阻断，避免部分执行
        for (MetaLookupApi.ModelBrief model : models) {
            int existing = countExistingRows(model, dataDate);
            if (existing > 0 && !confirm) {
                throw new BusinessException(ResultCode.DATA_EXISTS,
                        "期数 " + period + " 的「" + model.getModelName() + "」已有 " + existing
                                + " 行数据，重新生成将覆盖当期数据，是否继续？");
            }
            SysReportGeneration gen = latest(moduleId, model.getId(), period);
            if (gen != null && RUNNING.equals(gen.getStatus()) && !isTimeout(gen)) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR,
                        "「" + model.getModelName() + "」正在执行中，请勿重复提交");
            }
            if (createTodo && todoService.existsPending(model.getId(), period)) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR,
                        "请先删除当期报表待办任务再重新执行生成操作（"
                                + model.getModelName() + " / " + period + "）");
            }
            if (createTodo && todoService.existsHandled(model.getId(), period)) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR,
                        "该期该报表已有已办任务，请先删除已办任务再重新生成待办（"
                                + model.getModelName() + " / " + period + "）");
            }
        }

        LoginUser user = UserContext.get();
        String operatorId = user == null ? "SYSTEM" : user.getUserId();
        String operatorName = user == null ? "SYSTEM" : user.getRealName();
        List<ReportGenerateRunResult> results = new ArrayList<>();

        for (MetaLookupApi.ModelBrief model : models) {
            LocalDateTime start = LocalDateTime.now();
            SysReportGeneration gen = startGeneration(moduleId, model, period, dataDate, operatorId, operatorName, start);
            ReportGenerateRunResult result = new ReportGenerateRunResult();
            result.setModelId(model.getId());
            result.setModelName(model.getModelName());
            try {
                int rows = loadService.callProcedure(model.getId(), dataDate);
                finishGeneration(gen.getId(), COMPLETED, "执行成功", rows, start);
                result.setStatus(COMPLETED);
                result.setStatusName(statusName(COMPLETED));
                result.setRowCount(rows);
                result.setMessage("执行成功");
                log.info("报表生成成功 module={} model={} period={} rows={}",
                        moduleId, model.getModelCode(), period, rows);
                if (createTodo) {
                    try {
                        int todoCount = todoService.create(moduleId, module.getModuleCode(), model.getId(),
                                model.getModelName(), period, operatorId, operatorName);
                        result.setTodoCount(todoCount);
                        result.setMessage("执行成功，已生成 " + todoCount + " 条待办");
                    } catch (Exception te) {
                        String todoMessage = truncate(te.getMessage() == null ? te.toString() : te.getMessage());
                        result.setTodoCount(0);
                        result.setMessage("报表生成成功，但待办创建失败：" + todoMessage);
                        log.error("数据报送待办创建失败 module={} model={} period={} error={}",
                                moduleId, model.getModelCode(), period, todoMessage);
                    }
                }
            } catch (Exception e) {
                String message = truncate(e.getMessage() == null ? e.toString() : e.getMessage());
                finishGeneration(gen.getId(), FAILED, message, null, start);
                result.setStatus(FAILED);
                result.setStatusName(statusName(FAILED));
                result.setMessage(message);
                log.error("报表生成失败 module={} model={} period={} error={}",
                        moduleId, model.getModelCode(), period, message);
                try {
                    messageService.push(operatorId, operatorName, "GEN_ERROR",
                            "报表生成失败：" + model.getModelName(),
                            "期次 " + period + " 生成失败：" + message,
                            model.getId() + "|" + period, "/module/report-generate?moduleId=" + moduleId,
                            moduleId, module == null ? null : module.getModuleName());
                } catch (Exception me) { log.warn("生成失败消息推送异常: {}", me.getMessage()); }
            }
            results.add(result);
        }
        return results;
    }

    private MetaLookupApi.ModuleBrief requireModule(String moduleId) {
        MetaLookupApi.ModuleBrief module = metaLookupApi.module(moduleId);
        if (module == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "报送模块不存在: " + moduleId);
        }
        return module;
    }

    private boolean isAdmin() {
        LoginUser user = UserContext.get();
        return user != null && user.isSuperAdmin();
    }

    private MetaLookupApi.ModelBrief requireModel(String moduleId, String modelId) {
        MetaLookupApi.ModelBrief model = metaLookupApi.model(modelId);
        if (model == null || !moduleId.equals(model.getModuleId())
                || !"GBASE".equalsIgnoreCase(model.getDataLayer())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "报表不存在或不属于当前模块: " + modelId);
        }
        return model;
    }

    private SysReportGeneration startGeneration(String moduleId, MetaLookupApi.ModelBrief model, String period, String dataDate,
                                                 String operatorId, String operatorName, LocalDateTime start) {
        SysReportGeneration gen = latest(moduleId, model.getId(), period);
        if (gen == null) {
            gen = new SysReportGeneration();
            gen.setModuleId(moduleId);
            gen.setModelId(model.getId());
            gen.setPeriod(period);
            gen.setDataDate(LocalDate.parse(dataDate));
            gen.setOperatorId(operatorId);
            gen.setOperatorName(operatorName);
            gen.setStatus(RUNNING);
            gen.setRowCount(0);
            gen.setStartTime(start);
            generationMapper.insert(gen);
        } else {
            updateState(gen.getId(), RUNNING, null, 0, start, null, null);
            gen.setStatus(RUNNING);
        }
        return gen;
    }

    private void finishGeneration(String id, String status, String message, Integer rowCount, LocalDateTime start) {
        LocalDateTime end = LocalDateTime.now();
        updateState(id, status, message, rowCount, null, end, Duration.between(start, end).toMillis());
    }

    private void updateState(String id, String status, String message, Integer rowCount,
                             LocalDateTime start, LocalDateTime end, Long costMs) {
        LambdaUpdateWrapper<SysReportGeneration> uw = new LambdaUpdateWrapper<>();
        uw.eq(SysReportGeneration::getId, id)
                .set(SysReportGeneration::getStatus, status)
                .set(SysReportGeneration::getMessage, message)
                .set(SysReportGeneration::getRowCount, rowCount)
                .set(SysReportGeneration::getUpdateTime, LocalDateTime.now());
        if (start != null) uw.set(SysReportGeneration::getStartTime, start);
        if (end != null) uw.set(SysReportGeneration::getEndTime, end);
        if (costMs != null) uw.set(SysReportGeneration::getCostMs, costMs);
        generationMapper.update(null, uw);
    }

    private SysReportGeneration latest(String moduleId, String modelId, String period) {
        return generationMapper.selectOne(new QueryWrapper<SysReportGeneration>()
                .eq("MODULE_ID", moduleId)
                .eq("MODEL_ID", modelId)
                .eq("PERIOD", period)
                .orderByDesc("START_TIME")
                .last("LIMIT 1"));
    }

    private void normalizeTimeout(SysReportGeneration gen) {
        if (isTimeout(gen)) {
            LocalDateTime end = LocalDateTime.now();
            Long cost = gen.getStartTime() == null ? null : Duration.between(gen.getStartTime(), end).toMillis();
            updateState(gen.getId(), FAILED, "执行超时（超过 10 分钟，已自动置为失败）", null, null, end, cost);
            gen.setStatus(FAILED);
            gen.setMessage("执行超时（超过 10 分钟，已自动置为失败）");
            gen.setEndTime(end);
        }
    }

    private boolean isTimeout(SysReportGeneration gen) {
        return RUNNING.equals(gen.getStatus()) && gen.getStartTime() != null
                && gen.getStartTime().isBefore(LocalDateTime.now().minusMinutes(TIMEOUT_MINUTES));
    }

    /** @return 当期行数；-1 表示 GBase 未连通、无法检测 */
    private int countExistingRows(MetaLookupApi.ModelBrief model, String dataDate) {
        String table = TableNaming.reportTable(model.getTableName());
        if (table == null || !SAFE_IDENT.matcher(table).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "非法报表表名: " + table);
        }
        try {
            Long count = gbaseJdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM " + table + " WHERE LOAD_DT = ? AND DELETED = 0",
                    Long.class, java.sql.Date.valueOf(dataDate));
            return count == null ? 0 : count.intValue();
        } catch (Exception e) {
            log.warn("GBase 当期数据检测失败 model={} error={}", model.getModelCode(), e.getMessage());
            return -1;
        }
    }

    private String appendMessage(String origin, String extra) {
        return origin == null || origin.trim().isEmpty() ? extra : origin + "；" + extra;
    }

    private String statusName(String status) {
        if (RUNNING.equals(status)) return "执行中";
        if (COMPLETED.equals(status)) return "已完成";
        if (FAILED.equals(status)) return "失败";
        return "未跑批";
    }

    private String truncate(String value) {
        return value.length() > 2000 ? value.substring(0, 2000) : value;
    }
}
