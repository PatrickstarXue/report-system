package com.bank.report.system.monitor.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.monitor.dto.AlertQuery;
import com.bank.report.system.monitor.entity.Alert;
import com.bank.report.system.monitor.entity.AlertRule;

import java.util.List;
import java.util.Map;

public interface AlertService {

    PageResult<Alert> page(AlertQuery query);

    /** 预警统计：按级别与状态汇总，供首页/看板使用 */
    Map<String, Object> statistics();

    Alert get(String id);

    /** 处理预警：ACK 确认 / IGNORED 忽略 / CLOSED 关闭 */
    void handle(String id, String status, String remark);

    /** 批量处理 */
    int batchHandle(List<String> ids, String status, String remark);

    void delete(String id);

    List<AlertRule> rules();

    /** 修改指标阈值/级别/启停 */
    void updateRule(AlertRule rule);

    /** 手动触发一次扫描 */
    Map<String, Object> scan();

    /** 指标下拉选项 */
    List<Map<String, Object>> indicatorOptions();
}
