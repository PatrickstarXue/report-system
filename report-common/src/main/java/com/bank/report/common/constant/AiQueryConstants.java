package com.bank.report.common.constant;

/**
 * AI 服务跨服务只读查询常量。
 *
 * <p>report-ai 直连 DM(REPORT_SYS) 做聚合查询，不走 Feign。这些表名/字段名/状态值
 * 分属 meta/data/wf/sys 四个服务，集中在此处便于一处维护；任一服务改表结构时，
 * 先改这里并跑 {@code AiQueryConstantsTest} 与模型输出一致性检查。</p>
 *
 * <p>注意：只收敛「跨服务业务表」。AI 自有的 SYS_AI_* 表由 AI 服务自己维护，
 * 不在此列。</p>
 */
public final class AiQueryConstants {

    private AiQueryConstants() {}

    // ---------- 元数据域（report-meta） ----------
    public static final String T_META_MODULE = "SYS_META_MODULE";
    public static final String T_META_MODEL = "SYS_META_MODEL";
    public static final String T_META_FIELD = "SYS_META_FIELD";
    public static final String T_META_RULE = "SYS_META_RULE";

    // ---------- 报送数据域（report-data） ----------
    public static final String T_REPORT_GENERATION = "SYS_REPORT_GENERATION";
    public static final String T_VALIDATION_RESULT = "SYS_VALIDATION_RESULT";

    // ---------- 工作流域（report-wf） ----------
    public static final String T_WF_INSTANCE = "SYS_WF_INSTANCE";
    public static final String T_WF_TASK = "SYS_WF_TASK";
    public static final String T_WF_OPINION = "SYS_WF_OPINION";

    // ---------- 系统权限域（report-sys） ----------
    public static final String T_SYS_USER = "SYS_USER";
    public static final String T_SYS_ROLE = "SYS_ROLE";
    public static final String T_SYS_USER_ROLE = "SYS_USER_ROLE";
    public static final String T_SYS_ROLE_MODEL_PERMISSION = "SYS_ROLE_MODEL_PERMISSION";

    // ---------- 关键状态值 / 节点码 ----------
    /** 生成/流程的业务类型：报表生成 */
    public static final String BIZ_TYPE_REPORT_GENERATION = "REPORT_GENERATION";
    /** 表级权限动作：生成 */
    public static final String ACTION_GENERATE = "GENERATE";
    /** 经办节点编码，与 report-wf 的 ModuleWfConfigServiceImpl.OPERATOR_NODE_CODE 同值 */
    public static final String OPERATOR_NODE_CODE = "REPORT_GENERATION_TODO";

    /**
     * 从生成记录说明中剥离审批意见尾巴。
     *
     * <p>WorkflowStatusListener 终审时会把「；数据报送审批通过/驳回：意见」追加到
     * generation.message。AI 简报把它当失败原因展示会造成语义混淆，读取时截掉即可，
     * 无需改表结构或写入方。</p>
     */
    public static String stripApprovalOpinion(String message) {
        if (message == null) return null;
        int idx = message.indexOf("；数据报送审批通过");
        if (idx < 0) idx = message.indexOf("；数据报送审批驳回");
        return idx < 0 ? message : message.substring(0, idx);
    }
}
