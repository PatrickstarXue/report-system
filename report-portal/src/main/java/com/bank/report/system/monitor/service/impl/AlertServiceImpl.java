package com.bank.report.system.monitor.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.monitor.dto.AlertQuery;
import com.bank.report.system.monitor.entity.Alert;
import com.bank.report.system.monitor.entity.AlertRule;
import com.bank.report.system.monitor.mapper.AlertMapper;
import com.bank.report.system.monitor.mapper.AlertRuleMapper;
import com.bank.report.system.monitor.service.AlertIndicator;
import com.bank.report.system.monitor.service.AlertScanService;
import com.bank.report.system.monitor.service.AlertService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AlertServiceImpl implements AlertService {

    /** 允许的处理动作 */
    private static final List<String> HANDLE_STATUS = Arrays.asList("ACK", "IGNORED", "CLOSED");

    @Autowired private AlertMapper alertMapper;
    @Autowired private AlertRuleMapper alertRuleMapper;
    @Autowired private AlertScanService alertScanService;

    @Override
    public PageResult<Alert> page(AlertQuery query) {
        QueryWrapper<Alert> w = new QueryWrapper<>();
        w.eq("DELETED", 0);
        if (notBlank(query.getIndicator())) w.eq("INDICATOR", query.getIndicator());
        if (notBlank(query.getAlertLevel())) w.eq("ALERT_LEVEL", query.getAlertLevel());
        if (notBlank(query.getModuleId())) w.eq("MODULE_ID", query.getModuleId());
        if (notBlank(query.getPeriod())) w.eq("PERIOD", query.getPeriod());
        if (notBlank(query.getStatus())) {
            w.eq("STATUS", query.getStatus());
        } else if (Boolean.TRUE.equals(query.getOnlyOpen())) {
            w.in("STATUS", Arrays.asList("OPEN", "ACK", "HANDLING"));
        }
        if (notBlank(query.getKeyword())) {
            w.and(x -> x.like("ALERT_TITLE", query.getKeyword())
                    .or().like("MODULE_NAME", query.getKeyword())
                    .or().like("ALERT_CONTENT", query.getKeyword()));
        }
        // 未处理优先，其次按级别高低、时间倒序
        w.last("ORDER BY CASE STATUS WHEN 'OPEN' THEN 0 WHEN 'ACK' THEN 1 WHEN 'HANDLING' THEN 2 ELSE 9 END,"
                + " CASE ALERT_LEVEL WHEN 'HIGH' THEN 0 WHEN 'MEDIUM' THEN 1 ELSE 2 END, CREATE_TIME DESC");
        Page<Alert> page = alertMapper.selectPage(
                new Page<>(nvlInt(query.getPageNum(), 1), nvlInt(query.getPageSize(), 20)), w);
        return PageResult.of(page);
    }

    @Override
    public Map<String, Object> statistics() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("open", count("OPEN"));
        r.put("high", alertMapper.selectCount(new QueryWrapper<Alert>()
                .eq("DELETED", 0).eq("ALERT_LEVEL", "HIGH").in("STATUS", Arrays.asList("OPEN", "ACK", "HANDLING"))));
        r.put("total", alertMapper.selectCount(new QueryWrapper<Alert>().eq("DELETED", 0)));

        List<Map<String, Object>> byIndicator = new ArrayList<>();
        for (AlertIndicator ind : AlertIndicator.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("indicator", ind.name());
            m.put("indicatorName", ind.getDefaultName());
            m.put("count", alertMapper.selectCount(new QueryWrapper<Alert>()
                    .eq("DELETED", 0).eq("INDICATOR", ind.name())
                    .in("STATUS", Arrays.asList("OPEN", "ACK", "HANDLING"))));
            byIndicator.add(m);
        }
        r.put("byIndicator", byIndicator);
        return r;
    }

    private long count(String status) {
        return alertMapper.selectCount(new QueryWrapper<Alert>().eq("DELETED", 0).eq("STATUS", status));
    }

    @Override
    public Alert get(String id) {
        Alert a = alertMapper.selectById(id);
        if (a == null || (a.getDeleted() != null && a.getDeleted() == 1)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "预警不存在");
        }
        return a;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handle(String id, String status, String remark) {
        doHandle(get(id), status, remark);
        Alert upd = new Alert();
        upd.setId(id);
        upd.setStatus(status);
        upd.setHandleBy(currentName());
        upd.setHandleTime(LocalDateTime.now());
        upd.setHandleRemark(remark);
        upd.setUpdateBy(currentName());
        upd.setUpdateTime(LocalDateTime.now());
        alertMapper.updateById(upd);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int batchHandle(List<String> ids, String status, String remark) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择要处理的预警");
        }
        checkStatus(status);
        Alert upd = new Alert();
        upd.setStatus(status);
        upd.setHandleBy(currentName());
        upd.setHandleTime(LocalDateTime.now());
        upd.setHandleRemark(remark);
        upd.setUpdateBy(currentName());
        upd.setUpdateTime(LocalDateTime.now());
        return alertMapper.update(upd, new QueryWrapper<Alert>()
                .in("ID", ids).eq("DELETED", 0)
                .notIn("STATUS", Arrays.asList(status)));
    }

    private void doHandle(Alert a, String status, String remark) {
        checkStatus(status);
        if (status.equals(a.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "预警已处于该状态");
        }
        if ("CLOSED".equals(a.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "已关闭的预警不能再处理");
        }
    }

    private void checkStatus(String status) {
        if (status == null || !HANDLE_STATUS.contains(status.trim().toUpperCase())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "非法的处理动作: " + status);
        }
    }

    @Override
    public void delete(String id) {
        get(id);
        alertMapper.deleteById(id);
    }

    @Override
    public List<AlertRule> rules() {
        return alertRuleMapper.selectList(new QueryWrapper<AlertRule>()
                .eq("DELETED", 0).orderByAsc("SORT_NO"));
    }

    @Override
    public void updateRule(AlertRule rule) {
        if (rule.getId() == null || rule.getId().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "缺少指标 ID");
        }
        AlertRule exist = alertRuleMapper.selectById(rule.getId());
        if (exist == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "指标不存在");
        }
        // 指标编码与名称不允许改：编码与代码枚举绑定，名称随枚举走
        rule.setIndicator(null);
        rule.setIndicatorName(null);
        rule.setUpdateBy(currentName());
        rule.setUpdateTime(LocalDateTime.now());
        alertRuleMapper.updateById(rule);
    }

    @Override
    public Map<String, Object> scan() {
        return alertScanService.scan(currentName());
    }

    @Override
    public List<Map<String, Object>> indicatorOptions() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (AlertRule r : rules()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("value", r.getIndicator());
            m.put("label", r.getIndicatorName());
            list.add(m);
        }
        return list;
    }

    private String currentName() {
        LoginUser u = UserContext.get();
        if (u == null) return "SYSTEM";
        return notBlank(u.getRealName()) ? u.getRealName() : u.getUsername();
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private static int nvlInt(Integer v, int def) {
        return v == null || v <= 0 ? def : v;
    }
}
