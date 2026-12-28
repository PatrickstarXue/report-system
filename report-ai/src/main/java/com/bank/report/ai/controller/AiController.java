package com.bank.report.ai.controller;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.ai.client.ChatResult;
import com.bank.report.ai.config.AiProperties;
import com.bank.report.ai.dto.AiStatusVO;
import com.bank.report.ai.dto.ChatRequestDTO;
import com.bank.report.ai.dto.ChatResponseVO;
import com.bank.report.ai.prompt.DefaultPrompts;
import com.bank.report.ai.service.AiService;
import com.bank.report.common.api.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.Collections;
import java.util.Map;

/**
 * AI 能力接口。
 *
 * M0 阶段只提供状态查询与通用对话，用于验证「提示词 → 模型 → 审计」整条链路；
 * 业务场景（简报/归因/预审/问答/新规拆解）后续各自新增接口，统一走 AiService。
 */
@RestController
@RequirePermission("ai:use")
@RequestMapping("/api/ai")
public class AiController {

    @Autowired private AiService aiService;
    @Autowired private AiProperties properties;

    @GetMapping("/status")
    public Result<AiStatusVO> status() {
        AiStatusVO vo = new AiStatusVO();
        vo.setEnabled(properties.isEnabled());
        vo.setConfigured(properties.configured());
        vo.setProvider(properties.getProvider());
        vo.setModel(properties.getModel());
        vo.setBaseUrl(properties.getBaseUrl());
        vo.setChatPath(properties.getChatPath());
        vo.setScenes(new java.util.ArrayList<>(DefaultPrompts.all().keySet()));
        Collections.sort(vo.getScenes());
        return Result.ok(vo);
    }

    @PostMapping("/chat")
    public Result<ChatResponseVO> chat(@Valid @RequestBody ChatRequestDTO dto) {
        String scene = StringUtils.hasText(dto.getScene()) ? dto.getScene().trim() : "general";
        ChatResult result = StringUtils.hasText(dto.getSystemPrompt())
                ? aiService.askRaw(scene, null, dto.getSystemPrompt(), dto.getMessage())
                : aiService.ask(scene, null, Collections.singletonMap("message", dto.getMessage()));
        return Result.ok(toVO(result));
    }

    private ChatResponseVO toVO(ChatResult r) {
        ChatResponseVO vo = new ChatResponseVO();
        vo.setSuccess(r.isSuccess());
        vo.setContent(r.getContent());
        vo.setModel(r.getModel());
        vo.setLatencyMs(r.getLatencyMs());
        vo.setPromptTokens(r.getPromptTokens());
        vo.setCompletionTokens(r.getCompletionTokens());
        vo.setErrorMessage(r.getErrorMessage());
        return vo;
    }
}
