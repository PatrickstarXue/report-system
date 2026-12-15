package com.bank.report.common.util;

import com.bank.report.common.constant.AiQueryConstants;

/**
 * 报送进度「单表归类」公共口径。
 *
 * <p>报送全景（report-portal）与 AI 简报（report-ai）对同一张报表的进度归类
 * 原本各自实现、注释还互相矛盾（一个写「待重报」一个写「待提交」，实际都落在
 * generatedCount 同一桶）。这里把判定逻辑收敛到一处，避免将来改一边漏一边。</p>
 *
 * <p>只覆盖「归类计数」这一段；模块最终状态（finalizeStatus）与负责人解析两处
 * 展示口径本就不同，不在此工具范围内。</p>
 */
public final class OverviewClassifier {

    private OverviewClassifier() {}

    /** 单张报表的进度桶，调用方按此对各自的 VO 计数 +1 */
    public enum Bucket {
        COMPLETED, OPERATING, REVIEWING, FAILED, GENERATED, NONE
    }

    /**
     * 按流程状态 + 生成状态归类单张报表。
     *
     * @param wfStatus       流程实例状态（可为 null，表示未发起流程）
     * @param nodeCode       流程当前节点编码（可为 null）
     * @param genStatus      报表生成状态（可为 null）
     * @param operatorNodeCode 经办节点编码
     */
    public static Bucket classify(String wfStatus, String nodeCode, String genStatus,
                                  String operatorNodeCode) {
        if (wfStatus != null) {
            if ("APPROVED".equals(wfStatus)) return Bucket.COMPLETED;
            if ("RUNNING".equals(wfStatus)) {
                return operatorNodeCode != null && operatorNodeCode.equals(nodeCode)
                        ? Bucket.OPERATING : Bucket.REVIEWING;
            }
        }
        if ("FAILED".equals(genStatus)) return Bucket.FAILED;
        if ("COMPLETED".equals(genStatus)) return Bucket.GENERATED;
        // REJECTED/CANCELED（wfStatus 非空但非上面分支）仍计入 generatedCount
        if (wfStatus != null) return Bucket.GENERATED;
        return Bucket.NONE;
    }

    /** 使用默认经办节点编码的便捷重载 */
    public static Bucket classify(String wfStatus, String nodeCode, String genStatus) {
        return classify(wfStatus, nodeCode, genStatus, AiQueryConstants.OPERATOR_NODE_CODE);
    }
}
