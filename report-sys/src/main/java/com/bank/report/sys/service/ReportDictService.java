package com.bank.report.sys.service;

import com.bank.report.common.api.PageResult;

import java.util.List;
import java.util.Map;

/**
 * 报表字典：点击同步时从元数据聚合入库，其他时候只读快照表。
 */
public interface ReportDictService {

    /** 分页读取报表字典快照 */
    PageResult<Map<String, Object>> page(Integer pageNum, Integer pageSize, String keyword);

    /** 从 SYS_META_MODULE/MODEL/FIELD 聚合，覆盖写入快照表，返回同步行数 */
    int sync();

    /** 最近一次同步信息 */
    Map<String, Object> lastSync();

    /** 导出 Excel（读快照表），返回字节流 */
    byte[] export(String keyword);
}
