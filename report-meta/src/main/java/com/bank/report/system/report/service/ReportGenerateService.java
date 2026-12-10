package com.bank.report.system.report.service;

import com.bank.report.system.report.dto.ReportGenerateItem;
import com.bank.report.system.report.dto.ReportGenerateRunResult;

import java.util.List;

/** 报表生成：按当前模块 + 期次列出报表并调用对应数据加工存储过程 */
public interface ReportGenerateService {

    /** 当前模块下每张报表在指定期次的状态 */
    List<ReportGenerateItem> list(String moduleId, String period);

    /** 批量生成：逐表执行，单表失败不影响其他表 */
    List<ReportGenerateRunResult> run(String moduleId, List<String> modelIds, String period,
                                      boolean confirm, boolean createTodo);
}
