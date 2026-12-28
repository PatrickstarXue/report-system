package com.bank.report.system.monitor.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.monitor.dto.ErrorQuery;
import com.bank.report.system.monitor.entity.ReportError;
import com.bank.report.system.monitor.mapper.ReportErrorMapper;
import com.bank.report.system.monitor.service.ErrorHandleService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ErrorHandleServiceImpl implements ErrorHandleService {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandleServiceImpl.class);

    private static final List<String> TYPES =
            Arrays.asList("DATA", "FORMAT", "LOGIC", "TIMELINESS", "OTHER");
    private static final List<String> LEVELS = Arrays.asList("HIGH", "MEDIUM", "LOW");

    @Autowired private ReportErrorMapper errorMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    public PageResult<ReportError> page(ErrorQuery query) {
        QueryWrapper<ReportError> w = new QueryWrapper<>();
        w.eq("DELETED", 0);
        if (notBlank(query.getModuleId())) w.eq("MODULE_ID", query.getModuleId());
        if (notBlank(query.getModelId())) w.eq("MODEL_ID", query.getModelId());
        if (notBlank(query.getPeriod())) w.eq("PERIOD", query.getPeriod());
        if (notBlank(query.getErrorType())) w.eq("ERROR_TYPE", query.getErrorType());
        if (notBlank(query.getErrorLevel())) w.eq("ERROR_LEVEL", query.getErrorLevel());
        if (notBlank(query.getSource())) w.eq("SOURCE", query.getSource());
        if (notBlank(query.getAssigneeId())) w.eq("ASSIGNEE_ID", query.getAssigneeId());
        if (notBlank(query.getStatus())) {
            w.eq("STATUS", query.getStatus());
        } else if (Boolean.TRUE.equals(query.getOnlyOpen())) {
            w.in("STATUS", Arrays.asList("OPEN", "ASSIGNED", "HANDLING"));
        }
        if (notBlank(query.getKeyword())) {
            w.and(x -> x.like("ERROR_DESC", query.getKeyword())
                    .or().like("MODULE_NAME", query.getKeyword())
                    .or().like("MODEL_NAME", query.getKeyword())
                    .or().like("ERROR_NO", query.getKeyword())
                    .or().like("ASSIGNEE_NAME", query.getKeyword()));
        }
        w.last("ORDER BY CASE STATUS WHEN 'OPEN' THEN 0 WHEN 'ASSIGNED' THEN 1 WHEN 'HANDLING' THEN 2"
                + " WHEN 'RESOLVED' THEN 3 ELSE 9 END,"
                + " CASE ERROR_LEVEL WHEN 'HIGH' THEN 0 WHEN 'MEDIUM' THEN 1 ELSE 2 END, CREATE_TIME DESC");
        Page<ReportError> page = errorMapper.selectPage(
                new Page<>(nvlInt(query.getPageNum(), 1), nvlInt(query.getPageSize(), 20)), w);
        return PageResult.of(page);
    }

    @Override
    public Map<String, Object> statistics() {
        Map<String, Object> r = new LinkedHashMap<>();
        List<String> open = Arrays.asList("OPEN", "ASSIGNED", "HANDLING");
        r.put("open", errorMapper.selectCount(new QueryWrapper<ReportError>()
                .eq("DELETED", 0).in("STATUS", open)));
        r.put("high", errorMapper.selectCount(new QueryWrapper<ReportError>()
                .eq("DELETED", 0).eq("ERROR_LEVEL", "HIGH").in("STATUS", open)));
        r.put("resolved", errorMapper.selectCount(new QueryWrapper<ReportError>()
                .eq("DELETED", 0).eq("STATUS", "RESOLVED")));
        r.put("total", errorMapper.selectCount(new QueryWrapper<ReportError>().eq("DELETED", 0)));

        List<Map<String, Object>> byType = new ArrayList<>();
        for (String t : TYPES) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", t);
            m.put("count", errorMapper.selectCount(new QueryWrapper<ReportError>()
                    .eq("DELETED", 0).eq("ERROR_TYPE", t).in("STATUS", open)));
            byType.add(m);
        }
        r.put("byType", byType);
        return r;
    }

    @Override
    public ReportError get(String id) {
        ReportError e = errorMapper.selectById(id);
        if (e == null || (e.getDeleted() != null && e.getDeleted() == 1)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "差错记录不存在");
        }
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReportError create(ReportError error) {
        if (!notBlank(error.getErrorDesc())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请填写差错描述");
        }
        String type = notBlank(error.getErrorType()) ? error.getErrorType().toUpperCase() : "DATA";
        if (!TYPES.contains(type)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不支持的差错类型: " + error.getErrorType());
        }
        String level = notBlank(error.getErrorLevel()) ? error.getErrorLevel().toUpperCase() : "MEDIUM";
        if (!LEVELS.contains(level)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不支持的差错级别: " + error.getErrorLevel());
        }
        error.setId(null);
        error.setErrorNo(nextErrorNo());
        error.setErrorType(type);
        error.setErrorLevel(level);
        error.setSource("MANUAL");
        error.setStatus(notBlank(error.getAssigneeId()) ? "ASSIGNED" : "OPEN");
        error.setCreateBy(currentName());
        error.setCreateTime(LocalDateTime.now());
        error.setUpdateBy(currentName());
        error.setUpdateTime(LocalDateTime.now());
        error.setDeleted(0);
        // 模块名/报表名允许前端不传，按 ID 补齐，便于列表展示
        fillNames(error);
        errorMapper.insert(error);
        return error;
    }

    private void fillNames(ReportError error) {
        if (notBlank(error.getModuleId()) && !notBlank(error.getModuleName())) {
            error.setModuleName(queryName("SELECT MODULE_NAME FROM SYS_META_MODULE WHERE ID = ?", error.getModuleId()));
        }
        if (notBlank(error.getModelId()) && !notBlank(error.getModelName())) {
            error.setModelName(queryName("SELECT MODEL_NAME FROM SYS_META_MODEL WHERE ID = ?", error.getModelId()));
        }
    }

    private String queryName(String sql, String id) {
        try {
            List<String> list = jdbcTemplate.queryForList(sql, String.class, id);
            return list.isEmpty() ? null : list.get(0);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assign(String id, String assigneeId, String assigneeName, String remark) {
        ReportError e = get(id);
        if ("CLOSED".equals(e.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "已关闭的差错不能再指派");
        }
        if (!notBlank(assigneeId)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择处理人");
        }
        ReportError upd = new ReportError();
        upd.setId(id);
        upd.setAssigneeId(assigneeId);
        upd.setAssigneeName(notBlank(assigneeName) ? assigneeName
                : queryName("SELECT REAL_NAME FROM SYS_USER WHERE ID = ?", assigneeId));
        upd.setStatus("ASSIGNED");
        if (notBlank(remark)) upd.setHandleRemark(remark);
        upd.setUpdateBy(currentName());
        upd.setUpdateTime(LocalDateTime.now());
        errorMapper.updateById(upd);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resolve(String id, String remark) {
        ReportError e = get(id);
        if ("CLOSED".equals(e.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "已关闭的差错不能再处理");
        }
        ReportError upd = new ReportError();
        upd.setId(id);
        upd.setStatus("RESOLVED");
        upd.setHandleBy(currentName());
        upd.setHandleTime(LocalDateTime.now());
        upd.setHandleRemark(remark);
        upd.setUpdateBy(currentName());
        upd.setUpdateTime(LocalDateTime.now());
        errorMapper.updateById(upd);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void close(String id, String remark) {
        ReportError e = get(id);
        if ("CLOSED".equals(e.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "差错已关闭");
        }
        if (!"RESOLVED".equals(e.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请先处理完成再关闭");
        }
        ReportError upd = new ReportError();
        upd.setId(id);
        upd.setStatus("CLOSED");
        upd.setCloseBy(currentName());
        upd.setCloseTime(LocalDateTime.now());
        if (notBlank(remark)) upd.setHandleRemark(remark);
        upd.setUpdateBy(currentName());
        upd.setUpdateTime(LocalDateTime.now());
        errorMapper.updateById(upd);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int batchClose(List<String> ids, String remark) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择要关闭的差错");
        }
        ReportError upd = new ReportError();
        upd.setStatus("CLOSED");
        upd.setCloseBy(currentName());
        upd.setCloseTime(LocalDateTime.now());
        if (notBlank(remark)) upd.setHandleRemark(remark);
        upd.setUpdateBy(currentName());
        upd.setUpdateTime(LocalDateTime.now());
        return errorMapper.update(upd, new QueryWrapper<ReportError>()
                .in("ID", ids).eq("DELETED", 0).eq("STATUS", "RESOLVED"));
    }

    @Override
    public void delete(String id) {
        get(id);
        errorMapper.deleteById(id);
    }

    /**
     * 校验结果转差错：取该「报表+期次」未处理的不通过明细，逐条登记；
     * 同 RULE_ID + DATA_ID 已有记录则跳过，保证可重复执行。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int syncFromValidation(String modelId, String period) {
        if (!notBlank(modelId) || !notBlank(period)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "缺少报表或期次");
        }
        String sql = "SELECT r.ID, r.MODULE_ID, r.MODEL_ID, r.RULE_ID, r.RULE_CODE, r.RULE_NAME,"
                + " r.FIELD_CODE, r.FIELD_VALUE, r.ERROR_LEVEL, r.ERROR_MSG, r.ROW_NO, r.DATA_ID,"
                + " m.MODULE_NAME, mo.MODEL_NAME "
                + "FROM SYS_VALIDATION_RESULT r "
                + "LEFT JOIN SYS_META_MODULE m ON m.ID = r.MODULE_ID "
                + "LEFT JOIN SYS_META_MODEL mo ON mo.ID = r.MODEL_ID "
                + "WHERE r.DELETED = 0 AND r.STATUS = 'OPEN' AND r.MODEL_ID = ? AND r.PERIOD = ?";

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, modelId, period);
        int created = 0;
        for (Map<String, Object> row : rows) {
            String ruleId = str(row.get("RULE_ID"));
            String dataId = str(row.get("DATA_ID"));
            // 幂等：同规则同数据行已登记过则跳过
            QueryWrapper<ReportError> w = new QueryWrapper<ReportError>()
                    .eq("DELETED", 0).eq("MODEL_ID", modelId).eq("PERIOD", period)
                    .eq("SOURCE", "VALIDATION");
            if (ruleId != null) w.eq("RULE_ID", ruleId); else w.isNull("RULE_ID");
            if (dataId != null) w.eq("DATA_ID", dataId); else w.isNull("DATA_ID");
            if (errorMapper.selectCount(w) > 0) continue;

            ReportError e = new ReportError();
            e.setErrorNo(nextErrorNo());
            e.setModuleId(str(row.get("MODULE_ID")));
            e.setModuleName(str(row.get("MODULE_NAME")));
            e.setModelId(modelId);
            e.setModelName(str(row.get("MODEL_NAME")));
            e.setPeriod(period);
            e.setDataId(dataId);
            e.setRowNo(row.get("ROW_NO") == null ? null : Integer.valueOf(str(row.get("ROW_NO"))));
            e.setFieldCode(str(row.get("FIELD_CODE")));
            e.setErrorType("DATA");
            e.setErrorLevel(notBlank(str(row.get("ERROR_LEVEL"))) ? str(row.get("ERROR_LEVEL")) : "MEDIUM");
            String desc = str(row.get("ERROR_MSG"));
            if (!notBlank(desc)) desc = "校验规则未通过：" + nvl(str(row.get("RULE_NAME")), str(row.get("RULE_CODE")));
            e.setErrorDesc(desc);
            e.setSource("VALIDATION");
            e.setRuleId(ruleId);
            e.setStatus("OPEN");
            e.setCreateBy(currentName());
            e.setCreateTime(LocalDateTime.now());
            e.setUpdateBy(currentName());
            e.setUpdateTime(LocalDateTime.now());
            e.setDeleted(0);
            // 事务内不吞 SQL 异常：插入失败立即抛出回滚整批，避免 rollback-only 与静默丢失
            errorMapper.insert(e);
            created++;
        }
        return created;
    }

    private String nextErrorNo() {
        return "ER" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", (int) (Math.random() * 10000));
    }

    private String currentName() {
        LoginUser u = UserContext.get();
        if (u == null) return "SYSTEM";
        return notBlank(u.getRealName()) ? u.getRealName() : u.getUsername();
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String nvl(String v, String def) {
        return v == null || v.isEmpty() ? def : v;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private static int nvlInt(Integer v, int def) {
        return v == null || v <= 0 ? def : v;
    }
}
