package com.bank.report.common.constant;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AI 跨服务查询常量守卫。
 *
 * <p>表名分属 meta/data/wf/sys 四个服务，集中在此处维护。这些用例锁定表名字面值，
 * 避免有人误改后静默击穿 AI 四个场景的 SQL。</p>
 */
class AiQueryConstantsTest {

    @Test
    void externalTableNamesAreStable() {
        assertEquals("SYS_META_MODULE", AiQueryConstants.T_META_MODULE);
        assertEquals("SYS_META_MODEL", AiQueryConstants.T_META_MODEL);
        assertEquals("SYS_META_FIELD", AiQueryConstants.T_META_FIELD);
        assertEquals("SYS_META_RULE", AiQueryConstants.T_META_RULE);
        assertEquals("SYS_REPORT_GENERATION", AiQueryConstants.T_REPORT_GENERATION);
        assertEquals("SYS_VALIDATION_RESULT", AiQueryConstants.T_VALIDATION_RESULT);
        assertEquals("SYS_WF_INSTANCE", AiQueryConstants.T_WF_INSTANCE);
        assertEquals("SYS_WF_TASK", AiQueryConstants.T_WF_TASK);
        assertEquals("SYS_WF_OPINION", AiQueryConstants.T_WF_OPINION);
        assertEquals("SYS_USER", AiQueryConstants.T_SYS_USER);
        assertEquals("SYS_ROLE", AiQueryConstants.T_SYS_ROLE);
        assertEquals("SYS_USER_ROLE", AiQueryConstants.T_SYS_USER_ROLE);
        assertEquals("SYS_ROLE_MODEL_PERMISSION", AiQueryConstants.T_SYS_ROLE_MODEL_PERMISSION);
    }

    @Test
    void allExternalTablesUseSysPrefix() {
        List<String> tables = Arrays.asList(
                AiQueryConstants.T_META_MODULE, AiQueryConstants.T_META_MODEL,
                AiQueryConstants.T_META_FIELD, AiQueryConstants.T_META_RULE,
                AiQueryConstants.T_REPORT_GENERATION, AiQueryConstants.T_VALIDATION_RESULT,
                AiQueryConstants.T_WF_INSTANCE, AiQueryConstants.T_WF_TASK,
                AiQueryConstants.T_WF_OPINION, AiQueryConstants.T_SYS_USER,
                AiQueryConstants.T_SYS_ROLE, AiQueryConstants.T_SYS_USER_ROLE,
                AiQueryConstants.T_SYS_ROLE_MODEL_PERMISSION);
        for (String t : tables) {
            assertTrue(t.startsWith("SYS_"), t + " 应为 SYS_ 前缀物理表");
        }
        assertEquals(13, tables.size());
    }

    @Test
    void statusValuesAreStable() {
        assertEquals("REPORT_GENERATION", AiQueryConstants.BIZ_TYPE_REPORT_GENERATION);
        assertEquals("GENERATE", AiQueryConstants.ACTION_GENERATE);
    }

    @Test
    void stripApprovalOpinionRemovesApprovedTail() {
        assertEquals("第3行金额为空", AiQueryConstants.stripApprovalOpinion(
                "第3行金额为空；数据报送审批通过：同意，下次注意"));
        assertEquals("生成异常", AiQueryConstants.stripApprovalOpinion(
                "生成异常；数据报送审批通过：同意"));
    }

    @Test
    void stripApprovalOpinionHandlesRejectAndNull() {
        assertEquals("失败原因A",
                AiQueryConstants.stripApprovalOpinion("失败原因A；数据报送审批驳回：数据有误"));
        assertEquals(null, AiQueryConstants.stripApprovalOpinion(null));
        assertEquals("纯失败原因", AiQueryConstants.stripApprovalOpinion("纯失败原因"));
    }

    @Test
    void stripApprovalOpinionKeepsMessageWithoutApproval() {
        String msg = "第5行金额为空";
        assertEquals(msg, AiQueryConstants.stripApprovalOpinion(msg));
    }
}
