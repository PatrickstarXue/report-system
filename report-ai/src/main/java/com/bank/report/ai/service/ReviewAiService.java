package com.bank.report.ai.service;

import com.bank.report.ai.dto.SceneResultVO;

import java.util.List;
import java.util.Map;

/**
 * 审批预审（M3）。
 *
 * 输入「报表 + 期次」，汇总本期与上期的生成情况、校验情况、流程进展与历史审批意见，
 * 让模型给出审批人应重点复核的要点。不代替审批，不修改流程数据。
 */
public interface ReviewAiService {

    /** 可选的报表 + 期次（有生成记录或流程实例的） */
    List<Map<String, Object>> options();

    SceneResultVO latest(String modelId, String period);

    SceneResultVO analyze(String modelId, String period);
}
