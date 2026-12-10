package com.bank.report.ai.service;

import com.bank.report.ai.dto.SceneResultVO;

import java.util.List;
import java.util.Map;

/**
 * 校验失败归因（M2）。
 *
 * 输入「报表 + 期次」，把该期未通过明细按规则聚合后交给模型判断最可能的原因，
 * 模型不参与任何计算，也不修改校验结果。
 */
public interface ValidationAiService {

    /** 可选的报表 + 期次（只列有校验未通过记录的），供前端筛选 */
    List<Map<String, Object>> options();

    /** 读取已缓存的归因结论 */
    SceneResultVO latest(String modelId, String period);

    /** 重新归因并覆盖缓存 */
    SceneResultVO analyze(String modelId, String period);
}
