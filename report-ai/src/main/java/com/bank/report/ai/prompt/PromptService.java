package com.bank.report.ai.prompt;

/**
 * 提示词获取。
 *
 * 优先读 SYS_AI_PROMPT（改提示词不用重打包），没有配置时用代码内置的兜底模板，
 * 保证新场景上线不依赖数据初始化。
 */
public interface PromptService {

    PromptTemplate current(String scene);
}
