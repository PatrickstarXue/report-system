package com.bank.report.system.monitor.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.monitor.dto.ErrorQuery;
import com.bank.report.system.monitor.entity.ReportError;

import java.util.List;
import java.util.Map;

public interface ErrorHandleService {

    PageResult<ReportError> page(ErrorQuery query);

    /** 差错统计：按状态与级别汇总 */
    Map<String, Object> statistics();

    ReportError get(String id);

    /** 人工登记差错 */
    ReportError create(ReportError error);

    /** 指派处理人 */
    void assign(String id, String assigneeId, String assigneeName, String remark);

    /** 处理完成（填处理说明），状态置 RESOLVED */
    void resolve(String id, String remark);

    /** 关闭（需已处理） */
    void close(String id, String remark);

    /** 批量关闭 */
    int batchClose(List<String> ids, String remark);

    void delete(String id);

    /**
     * 校验结果转差错：把某「报表+期次」未处理的不通过明细批量登记为差错，
     * 已登记过的跳过（同 RULE_ID + DATA_ID 不重复）。
     */
    int syncFromValidation(String modelId, String period);
}
