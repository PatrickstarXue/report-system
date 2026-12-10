package com.bank.report.system.report.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.report.dto.ReapplyQuery;
import com.bank.report.system.report.dto.ReapplyVO;

public interface ReapplyService {

    PageResult<ReapplyVO> page(ReapplyQuery query);

    /** 删除已办任务并重新生成当期待办（轮次 +1） */
    int reapply(String modelId, String period);
}
