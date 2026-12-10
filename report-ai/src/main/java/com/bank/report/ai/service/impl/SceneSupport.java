package com.bank.report.ai.service.impl;

import com.bank.report.ai.client.ChatResult;
import com.bank.report.ai.dto.SceneResultVO;
import com.bank.report.ai.service.AiService;
import com.bank.report.ai.service.InsightService;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;

/**
 * 场景公共装配：调模型 → 落缓存 → 组装返回对象。
 *
 * 各场景只负责「聚合数据 + 渲染变量 + 给出摘要/明细」，
 * 缓存、审计、失败降级在这里统一处理，避免每个场景各写一套。
 */
@Component
public class SceneSupport {

    @Autowired private AiService aiService;
    @Autowired private InsightService insightService;

    /** 只读缓存；没有缓存时 exists=false，但仍带回摘要与明细 */
    public SceneResultVO fromCache(String scene, String bizId, String summary, Object detail) {
        SceneResultVO vo = base(scene, bizId, summary, detail);
        InsightService.InsightRecord record = insightService.find(scene, bizId);
        if (record == null) return vo;
        vo.setExists(true);
        vo.setCached(true);
        vo.setContent(record.content);
        vo.setModel(record.model);
        vo.setLatencyMs(record.latencyMs);
        vo.setPromptTokens(record.promptTokens);
        vo.setCompletionTokens(record.completionTokens);
        vo.setGenerateTime(record.createTime);
        vo.setGenerateBy(record.createBy);
        return vo;
    }

    /** 调模型并覆盖缓存；模型失败时降级返回旧缓存 */
    public SceneResultVO run(String scene, String bizId, Map<String, Object> vars,
                             String summary, Object detail) {
        SceneResultVO vo = base(scene, bizId, summary, detail);

        LoginUser user = UserContext.get();
        String userName = user == null ? null
                : (StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());

        ChatResult result = aiService.ask(scene, bizId, vars);
        if (!result.isSuccess()) {
            vo.setErrorMessage(result.getErrorMessage());
            InsightService.InsightRecord old = insightService.find(scene, bizId);
            if (old != null) {
                vo.setExists(true);
                vo.setCached(true);
                vo.setContent(old.content);
                vo.setModel(old.model);
                vo.setGenerateTime(old.createTime);
                vo.setGenerateBy(old.createBy);
            }
            return vo;
        }

        insightService.save(InsightService.InsightRecord.of(scene, bizId, result, userName));
        vo.setExists(true);
        vo.setCached(false);
        vo.setContent(result.getContent());
        vo.setModel(result.getModel());
        vo.setLatencyMs(result.getLatencyMs());
        vo.setPromptTokens(result.getPromptTokens());
        vo.setCompletionTokens(result.getCompletionTokens());
        vo.setGenerateBy(userName);
        vo.setGenerateTime(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        return vo;
    }

    /** 调模型但不落缓存（用于知识问答这类无状态场景） */
    public SceneResultVO runNoCache(String scene, String bizId, Map<String, Object> vars,
                                    String summary, Object detail) {
        SceneResultVO vo = base(scene, bizId, summary, detail);
        ChatResult result = aiService.ask(scene, bizId, vars);
        if (!result.isSuccess()) {
            vo.setErrorMessage(result.getErrorMessage());
            return vo;
        }
        LoginUser user = UserContext.get();
        vo.setExists(true);
        vo.setContent(result.getContent());
        vo.setModel(result.getModel());
        vo.setLatencyMs(result.getLatencyMs());
        vo.setPromptTokens(result.getPromptTokens());
        vo.setCompletionTokens(result.getCompletionTokens());
        vo.setGenerateBy(user == null ? null
                : (StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername()));
        vo.setGenerateTime(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        return vo;
    }

    private SceneResultVO base(String scene, String bizId, String summary, Object detail) {
        SceneResultVO vo = new SceneResultVO();
        vo.setScene(scene);
        vo.setBizId(bizId);
        vo.setSummary(summary);
        vo.setDetail(detail);
        return vo;
    }
}
