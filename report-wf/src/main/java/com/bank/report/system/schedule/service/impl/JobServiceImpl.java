package com.bank.report.system.schedule.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.schedule.dto.ExecutionQuery;
import com.bank.report.system.schedule.dto.JobQuery;
import com.bank.report.system.schedule.entity.SysJob;
import com.bank.report.system.schedule.entity.SysJobExecution;
import com.bank.report.system.schedule.entity.SysJobPlan;
import com.bank.report.system.schedule.mapper.SysJobExecutionMapper;
import com.bank.report.system.schedule.mapper.SysJobMapper;
import com.bank.report.system.schedule.mapper.SysJobPlanMapper;
import com.bank.report.system.schedule.service.JobService;
import com.bank.report.system.schedule.service.JavaJobRegistry;
import com.bank.report.system.report.util.ReportPeriod;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class JobServiceImpl extends ServiceImpl<SysJobMapper, SysJob> implements JobService {

    private static final String STATUS_RUNNING = "RUNNING";
    private static final String STATUS_SUCCESS = "SUCCESS";
    private static final String STATUS_FAILED = "FAILED";
    private static final String TRIGGER_MANUAL = "MANUAL";

    @Autowired private SysJobExecutionMapper executionMapper;
    @Autowired private SysJobPlanMapper planMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("gbaseJdbcTemplate")
    private JdbcTemplate gbaseJdbcTemplate;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JavaJobRegistry javaJobRegistry;

    @Override
    public PageResult<SysJob> page(JobQuery query) {
        QueryWrapper<SysJob> w = new QueryWrapper<>();
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            w.and(x -> x.like("JOB_NAME", kw).or().like("JOB_CODE", kw)
                    .or().like("PROC_NAME", kw).or().like("JOB_DESC", kw));
        }
        if (query.getStatus() != null) w.eq("STATUS", query.getStatus());
        if (StringUtils.hasText(query.getJobType())) w.eq("JOB_TYPE", query.getJobType().trim().toUpperCase(Locale.ROOT));
        if (StringUtils.hasText(query.getCategory())) w.eq("CATEGORY", query.getCategory().trim());
        w.orderByDesc("CREATE_TIME");
        IPage<SysJob> p = page(new Page<>(query.getPageNum(), query.getPageSize()), w);
        return PageResult.of(p);
    }

    @Override
    public List<String> categories() {
        List<Object> raw = baseMapper.selectObjs(new QueryWrapper<SysJob>()
                .select("DISTINCT CATEGORY").isNotNull("CATEGORY").orderByAsc("CATEGORY"));
        List<String> out = new ArrayList<>();
        if (raw != null) {
            for (Object o : raw) {
                if (o != null && !o.toString().trim().isEmpty()) out.add(o.toString().trim());
            }
        }
        return out;
    }

    @Override
    public List<Map<String, Object>> javaHandlers() {
        return javaJobRegistry.options();
    }

    @Override
    public void saveJob(SysJob job) {
        if (!StringUtils.hasText(job.getJobCode())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入作业编码");
        }
        if (!StringUtils.hasText(job.getJobName())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入作业名称");
        }
        String jobType = StringUtils.hasText(job.getJobType())
                ? job.getJobType().trim().toUpperCase(Locale.ROOT) : "PROC";
        if (!"PROC".equals(jobType) && !"JAVA".equals(jobType)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "作业类型仅支持 PROC / JAVA");
        }
        job.setJobType(jobType);
        if (!StringUtils.hasText(job.getCategory())) job.setCategory("通用作业");
        job.setCategory(job.getCategory().trim());

        if ("JAVA".equals(jobType)) {
            if (!StringUtils.hasText(job.getJavaCode()) || !javaJobRegistry.exists(job.getJavaCode())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "请选择已注册的 JAVA 作业接口");
            }
            job.setJavaCode(job.getJavaCode().trim());
            job.setProcName("JAVA:" + job.getJavaCode().trim());
            job.setDbType("JAVA");
        } else {
            validateProcName(job.getProcName());
            if (!StringUtils.hasText(job.getDbType())) job.setDbType("DM");
            String dbType = job.getDbType().toUpperCase(Locale.ROOT);
            if (!"DM".equals(dbType) && !"GBASE".equals(dbType)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "仅支持达梦 DM / GBase 存储过程");
            }
            job.setDbType(dbType);
            job.setJavaCode(null);
        }
        if (job.getStatus() == null) job.setStatus(1);
        SysJob exists = getOne(new QueryWrapper<SysJob>()
                .eq("JOB_CODE", job.getJobCode().trim())
                .ne(StringUtils.hasText(job.getId()), "ID", job.getId())
                .last("LIMIT 1"));
        if (exists != null) throw new BusinessException(ResultCode.DATA_EXISTS, "作业编码已存在");
        job.setJobCode(job.getJobCode().trim());
        saveOrUpdate(job);
    }

    @Override
    public void deleteJob(String id) {
        List<SysJobPlan> plans = planMapper.selectList(null);
        for (SysJobPlan plan : plans) {
            if (id.equals(plan.getJobId()) || graphReferences(plan.getGraphDef(), id)) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR, "该作业已被计划引用，请先移除或删除对应计划");
            }
        }
        removeById(id);
    }

    private boolean graphReferences(String graphDef, String jobId) {
        if (!StringUtils.hasText(graphDef)) return false;
        try {
            com.bank.report.system.schedule.dto.JobGraph graph =
                    objectMapper.readValue(graphDef, com.bank.report.system.schedule.dto.JobGraph.class);
            return graph.getNodes() != null && graph.getNodes().stream()
                    .anyMatch(n -> jobId.equals(n.getJobId()));
        } catch (Exception e) {
            return graphDef.contains(jobId);
        }
    }

    @Override
    public void toggle(String id, Integer status) {
        SysJob job = getById(id);
        if (job == null) throw new BusinessException(ResultCode.DATA_NOT_FOUND, "作业不存在");
        job.setStatus(status == null ? 0 : status);
        updateById(job);
    }

    @Override
    public String execute(String jobId) {
        return execute(jobId, (String) null);
    }

    @Override
    public String execute(String jobId, String paramOverride) {
        return execute(jobId, null, TRIGGER_MANUAL, null, null, paramOverride);
    }

    @Override
    public String execute(String jobId, String planId, String triggerType) {
        return execute(jobId, planId, triggerType, null, null);
    }

    @Override
    public String execute(String jobId, String planId, String triggerType, String runId, String period) {
        return execute(jobId, planId, triggerType, runId, period, null);
    }

    @Override
    public String execute(String jobId, String planId, String triggerType, String runId, String period, String paramOverride) {
        SysJob job = getById(jobId);
        if (job == null) throw new BusinessException(ResultCode.DATA_NOT_FOUND, "作业不存在");
        if (!Integer.valueOf(1).equals(job.getStatus())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "作业已停用，不能执行");
        }
        String jobType = StringUtils.hasText(job.getJobType()) ? job.getJobType().toUpperCase(Locale.ROOT) : "PROC";

        String trigger = StringUtils.hasText(triggerType) ? triggerType : TRIGGER_MANUAL;
        LocalDateTime start = LocalDateTime.now();
        SysJobExecution execution = new SysJobExecution();
        execution.setJobId(job.getId());
        execution.setJobName(job.getJobName());
        execution.setJobType(jobType);
        execution.setPlanId(planId);
        execution.setRunId(runId);
        execution.setPeriod(period);
        execution.setTriggerType(trigger);
        execution.setStatus(STATUS_RUNNING);
        execution.setStartTime(start);
        LoginUser user = currentUserSafe();
        execution.setOperatorId(user == null ? null : user.getUserId());
        execution.setOperatorName(user == null ? "SYSTEM" : user.getRealName());
        executionMapper.insert(execution);

        String effectiveParamDef = StringUtils.hasText(paramOverride) ? paramOverride : job.getParamDef();
        try {
            if ("JAVA".equals(jobType)) {
                callJavaHandler(job.getJavaCode(), effectiveParamDef, period);
            } else {
                callProcedure(job.getProcName(), effectiveParamDef, job.getDbType(), period);
            }
            finish(execution, STATUS_SUCCESS, "执行成功", start);
            return execution.getId();
        } catch (Exception e) {
            finish(execution, STATUS_FAILED, truncate(e.getMessage() == null ? e.toString() : e.getMessage()), start);
            throw new BusinessException(ResultCode.DB_ERROR, "作业执行失败：" + e.getMessage());
        }
    }

    @Override
    public PageResult<SysJobExecution> executions(ExecutionQuery query) {
        QueryWrapper<SysJobExecution> w = new QueryWrapper<>();
        if (StringUtils.hasText(query.getJobId())) w.eq("JOB_ID", query.getJobId());
        if (StringUtils.hasText(query.getPlanId())) w.eq("PLAN_ID", query.getPlanId());
        if (StringUtils.hasText(query.getRunId())) w.eq("RUN_ID", query.getRunId());
        if (StringUtils.hasText(query.getPeriod())) w.eq("PERIOD", query.getPeriod());
        if (StringUtils.hasText(query.getStatus())) w.eq("STATUS", query.getStatus());
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            w.and(x -> x.like("JOB_NAME", kw).or().like("MESSAGE", kw));
        }
        w.orderByDesc("START_TIME");
        IPage<SysJobExecution> p = executionMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), w);
        return PageResult.of(p);
    }

    private void callJavaHandler(String javaCode, String paramDef, String period) throws Exception {
        Map<String, Object> params = new LinkedHashMap<>();
        if (StringUtils.hasText(paramDef)) {
            List<Map<String, Object>> rows = objectMapper.readValue(paramDef,
                    new TypeReference<List<Map<String, Object>>>() {});
            for (Map<String, Object> row : rows) {
                Object name = row == null ? null : row.get("name");
                if (name != null && !String.valueOf(name).trim().isEmpty()) {
                    params.put(String.valueOf(name).trim(), row.get("value"));
                }
            }
        }
        // 计划运行时自动注入运行期次；作业参数显式配置的 period 优先
        if (StringUtils.hasText(period) && !params.containsKey("period")) {
            params.put("period", period);
        }
        javaJobRegistry.execute(javaCode, params);
    }

    private void finish(SysJobExecution execution, String status, String message, LocalDateTime start) {
        execution.setStatus(status);
        execution.setMessage(message);
        execution.setEndTime(LocalDateTime.now());
        execution.setCostMs(java.time.Duration.between(start, execution.getEndTime()).toMillis());
        executionMapper.updateById(execution);
    }

    private void callProcedure(String procName, String paramDef, String dbType, String period) throws Exception {
        List<Map<String, Object>> params = Collections.emptyList();
        if (StringUtils.hasText(paramDef)) {
            params = objectMapper.readValue(paramDef, new TypeReference<List<Map<String, Object>>>() {});
        }
        // 计划运行时用运行期次替换 ${period} 占位符为 yyyy-MM-dd；手动执行缺省取当天
        String dataDate = StringUtils.hasText(period) ? ReportPeriod.toDataDate(period) : LocalDate.now().toString();
        for (Map<String, Object> p : params) {
            if (p == null) continue;
            Object v = p.get("value");
            if (v != null && String.valueOf(v).contains("${period}")) {
                p.put("value", String.valueOf(v).replace("${period}", dataDate));
            }
        }
        final List<Map<String, Object>> finalParams = params;
        boolean gbase = "GBASE".equalsIgnoreCase(dbType);

        if (gbase) {
            // GBase 9.5 必须用原生 CALL proc('v', 123)；其 JDBC 不支持 {call ?} 占位符转义
            StringBuilder call = new StringBuilder("CALL ").append(procName).append("(");
            for (int i = 0; i < finalParams.size(); i++) {
                if (i > 0) call.append(",");
                call.append(sqlLiteral(finalParams.get(i)));
            }
            call.append(")");
            gbaseJdbcTemplate.execute(call.toString());
            return;
        }

        StringBuilder sql = new StringBuilder("{call ").append(procName).append("(");
        for (int i = 0; i < finalParams.size(); i++) {
            if (i > 0) sql.append(",");
            sql.append("?");
        }
        sql.append(")}");

        jdbcTemplate.execute((Connection conn) -> {
            try (CallableStatement cs = conn.prepareCall(sql.toString())) {
                for (int i = 0; i < finalParams.size(); i++) {
                    bindParam(cs, i + 1, finalParams.get(i));
                }
                cs.execute();
            } catch (SQLException e) {
                throw new RuntimeException(e);
            }
            return null;
        });
    }

    /** GBase 原生 CALL 参数转 SQL 字面量：数值必须为合法数字，字符串转义反斜杠与控制字符 */
    private String sqlLiteral(Map<String, Object> param) {
        Object raw = param == null ? null : param.get("value");
        if (raw == null) return "NULL";
        String type = String.valueOf(param.getOrDefault("type", "VARCHAR")).toUpperCase(Locale.ROOT);
        String text = String.valueOf(raw).trim();
        if (text.isEmpty()) return "NULL";
        switch (type) {
            case "INTEGER":
                try {
                    return Integer.toString(Integer.parseInt(text));
                } catch (NumberFormatException e) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "整数参数格式非法: " + text);
                }
            case "BIGINT":
                try {
                    return Long.toString(Long.parseLong(text));
                } catch (NumberFormatException e) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "长整数参数格式非法: " + text);
                }
            case "DECIMAL":
                try {
                    return new BigDecimal(text).toPlainString();
                } catch (NumberFormatException e) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "小数参数格式非法: " + text);
                }
            case "BOOLEAN":
                if ("true".equalsIgnoreCase(text) || "1".equals(text)) return "TRUE";
                if ("false".equalsIgnoreCase(text) || "0".equals(text)) return "FALSE";
                throw new BusinessException(ResultCode.PARAM_ERROR, "布尔参数仅支持 true/false");
            default:
                return "'" + escapeGbaseString(text) + "'";
        }
    }

    /** GBase(MySQL 兼容)字符串转义：反斜杠、单引号与控制字符一并处理，防止闭合字面量注入 */
    private String escapeGbaseString(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '\'': sb.append("''"); break;
                case '\0': sb.append("\\0"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\u001a': sb.append("\\Z"); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }

    private void bindParam(CallableStatement cs, int index, Map<String, Object> param) throws SQLException {
        String type = String.valueOf(param.getOrDefault("type", "VARCHAR")).toUpperCase(Locale.ROOT);
        Object raw = param.get("value");
        if (raw == null || String.valueOf(raw).isEmpty()) {
            cs.setNull(index, Types.VARCHAR);
            return;
        }
        switch (type) {
            case "INTEGER":
                cs.setInt(index, Integer.parseInt(String.valueOf(raw)));
                break;
            case "BIGINT":
                cs.setLong(index, Long.parseLong(String.valueOf(raw)));
                break;
            case "DECIMAL":
                cs.setBigDecimal(index, new BigDecimal(String.valueOf(raw)));
                break;
            case "DATE":
                cs.setDate(index, java.sql.Date.valueOf(LocalDate.parse(String.valueOf(raw))));
                break;
            case "TIMESTAMP":
                cs.setTimestamp(index, Timestamp.valueOf(String.valueOf(raw).replace('T', ' ')));
                break;
            case "BOOLEAN":
                cs.setBoolean(index, Boolean.parseBoolean(String.valueOf(raw)));
                break;
            default:
                cs.setString(index, String.valueOf(raw));
        }
    }

    private void validateProcName(String procName) {
        if (!StringUtils.hasText(procName)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入存储过程名");
        }
        if (!procName.trim().matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?")) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "存储过程名格式不正确，仅支持字母数字下划线或 SCHEMA.PROC");
        }
    }

    private String truncate(String value) {
        return value.length() > 4000 ? value.substring(0, 4000) : value;
    }

    private LoginUser currentUserSafe() {
        return UserContext.get();
    }
}
