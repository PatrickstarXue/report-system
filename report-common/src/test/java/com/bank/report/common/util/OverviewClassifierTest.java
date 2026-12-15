package com.bank.report.common.util;

import com.bank.report.common.constant.AiQueryConstants;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 报送进度归类口径守卫。
 *
 * <p>report-portal 报送全景与 report-ai 简报共用此判定；这些用例锁定每个分支，
 * 防止将来只改一边导致同一张报表显示不同状态。</p>
 */
class OverviewClassifierTest {

    private static final String OP = AiQueryConstants.OPERATOR_NODE_CODE;

    @Test
    void approvedIsCompleted() {
        assertEquals(OverviewClassifier.Bucket.COMPLETED,
                OverviewClassifier.classify("APPROVED", null, null, OP));
    }

    @Test
    void runningAtOperatorNodeIsOperating() {
        assertEquals(OverviewClassifier.Bucket.OPERATING,
                OverviewClassifier.classify("RUNNING", OP, null, OP));
    }

    @Test
    void runningAtOtherNodeIsReviewing() {
        assertEquals(OverviewClassifier.Bucket.REVIEWING,
                OverviewClassifier.classify("RUNNING", "SOME_REVIEW_NODE", null, OP));
        assertEquals(OverviewClassifier.Bucket.REVIEWING,
                OverviewClassifier.classify("RUNNING", null, null, OP));
    }

    @Test
    void failedGenerationIsFailed() {
        assertEquals(OverviewClassifier.Bucket.FAILED,
                OverviewClassifier.classify(null, null, "FAILED", OP));
        // 流程已结束 REJECTED 但生成失败时仍优先算失败
        assertEquals(OverviewClassifier.Bucket.FAILED,
                OverviewClassifier.classify("REJECTED", null, "FAILED", OP));
    }

    @Test
    void completedGenerationIsGenerated() {
        assertEquals(OverviewClassifier.Bucket.GENERATED,
                OverviewClassifier.classify(null, null, "COMPLETED", OP));
    }

    @Test
    void rejectedOrCanceledWithWfCountsAsGenerated() {
        assertEquals(OverviewClassifier.Bucket.GENERATED,
                OverviewClassifier.classify("REJECTED", null, null, OP));
        assertEquals(OverviewClassifier.Bucket.GENERATED,
                OverviewClassifier.classify("CANCELED", null, "NOT_RUN", OP));
    }

    @Test
    void noWfNoGenerationIsNone() {
        assertEquals(OverviewClassifier.Bucket.NONE,
                OverviewClassifier.classify(null, null, null, OP));
        assertEquals(OverviewClassifier.Bucket.NONE,
                OverviewClassifier.classify(null, null, "NOT_RUN", OP));
    }

    @Test
    void wfTakesPrecedenceOverGeneration() {
        // 流程 APPROVED 时无论生成状态如何都算完成
        assertEquals(OverviewClassifier.Bucket.COMPLETED,
                OverviewClassifier.classify("APPROVED", OP, "FAILED", OP));
    }

    @Test
    void defaultOverloadUsesSameOperatorNode() {
        assertEquals(OverviewClassifier.classify("RUNNING", OP, null, OP),
                OverviewClassifier.classify("RUNNING", OP, null));
    }

    @Test
    void operatorNodeMatchesWfConstant() {
        // 经办节点编码必须与 report-wf 的 ModuleWfConfigServiceImpl.OPERATOR_NODE_CODE 同值
        assertEquals("REPORT_GENERATION_TODO", AiQueryConstants.OPERATOR_NODE_CODE);
    }
}
