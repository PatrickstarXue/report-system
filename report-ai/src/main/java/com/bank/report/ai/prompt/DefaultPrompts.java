package com.bank.report.ai.prompt;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 代码内置的兜底提示词。
 *
 * 只有 SYS_AI_PROMPT 里没配某个场景时才会用到；
 * 调优提示词请改数据库，不需要改这里、也不需要重打包。
 */
public final class DefaultPrompts {

    private DefaultPrompts() {
    }

    private static final Map<String, PromptTemplate> DEFAULTS = new HashMap<>();

    static {
        register("general",
                "你是银行监管报送系统的助手。回答要具体、可执行，不确定的地方直接说不确定，不要编造制度条款或数据。",
                "{{message}}");

        register("brief",
                "你是银行监管报送的分析助手。下面是各报送模块的当期进度数据，"
                        + "请用中文写一段给管理层看的简报：先给一句总体结论，再点出需要关注的模块和原因"
                        + "（优先关注生成失败、校验未通过多、待办超期的模块），最后给行动建议。"
                        + "只依据给定数据，不要编造数字。控制在 400 字以内，用简短分条，不要用表格。",
                "生成日期：{{period}}\n模块进度数据：\n{{modules}}");

        register("validation",
                "你是银行监管报送的数据质量助手。下面是某张报表本期校验未通过的明细与规则，"
                        + "请判断最可能的原因（填报问题、源数据未就绪、口径理解偏差等），并给出可执行的修复步骤。"
                        + "不要编造未给出的信息。控制在 300 字以内。",
                "报表：{{modelName}}　期次：{{period}}\n未通过明细：\n{{failures}}");

        register("review",
                "你是银行监管报送的审批辅助助手。下面是某张报表本期与上期的关键变化及校验情况，"
                        + "请输出审批人需要重点复核的要点，按重要性排序，指出可疑波动与建议核对方向。"
                        + "只依据给定数据。控制在 300 字以内。",
                "报表：{{modelName}}　期次：{{period}}\n本期与上期变化：\n{{diff}}\n校验情况：\n{{validation}}");

        register("qa",
                "你是银行监管报送的制度问答助手。只根据下面检索到的资料回答问题，"
                        + "并在答案末尾用【来源】列出引用的资料标题；资料里没有的内容直接说没有，不要编造。",
                "参考资料：\n{{context}}\n\n问题：{{question}}");

        register("change",
                "你是银行监管报送的规则分析助手。下面是监管发文/填报说明的节选，以及系统现有的字段与校验规则，"
                        + "请逐条列出需要变更的内容。每条必须单独一行，格式严格为："
                        + "变更类型|目标对象|现状|建议值|理由（用半角竖线分隔，五个字段都要有，"
                        + "变更类型只能取 字段新增/字段删除/口径变更/校验要求）。"
                        + "只依据给定内容，不要编造；没有变更就输出「无变更」。",
                "发文节选：\n{{document}}\n\n现有字段与规则：\n{{current}}");
    }

    private static void register(String scene, String system, String user) {
        PromptTemplate t = new PromptTemplate();
        t.setScene(scene);
        t.setSystemPrompt(system);
        t.setUserTemplate(user);
        t.setVersion(0);
        t.setFromDb(false);
        DEFAULTS.put(scene, t);
    }

    public static PromptTemplate of(String scene) {
        return DEFAULTS.get(scene);
    }

    public static Map<String, PromptTemplate> all() {
        return Collections.unmodifiableMap(DEFAULTS);
    }
}
