package com.bank.report.ai.prompt;

import lombok.Data;

import java.util.Map;

/** 一个场景当前生效的提示词模板 */
@Data
public class PromptTemplate {

    private String scene;
    private String systemPrompt;
    private String userTemplate;
    private Integer version;
    /** true 表示来自数据库（可热调），false 表示代码内置兜底 */
    private boolean fromDb;

    /** 把 {{key}} 占位符替换成实际值；未提供的占位符原样保留，便于排查 */
    public String renderUser(Map<String, Object> vars) {
        return render(userTemplate, vars);
    }

    public String renderSystem(Map<String, Object> vars) {
        return render(systemPrompt, vars);
    }

    private String render(String template, Map<String, Object> vars) {
        if (template == null) return "";
        if (vars == null || vars.isEmpty()) return template;
        String out = template;
        for (Map.Entry<String, Object> e : vars.entrySet()) {
            String key = "{{" + e.getKey() + "}}";
            String value = e.getValue() == null ? "" : String.valueOf(e.getValue());
            out = out.replace(key, value);
        }
        return out;
    }
}
