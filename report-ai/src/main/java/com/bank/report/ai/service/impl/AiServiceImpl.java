package com.bank.report.ai.service.impl;

import com.bank.report.ai.audit.AiAuditService;
import com.bank.report.ai.audit.AuditRecord;
import com.bank.report.ai.client.ChatClient;
import com.bank.report.ai.client.ChatRequest;
import com.bank.report.ai.client.ChatResult;
import com.bank.report.ai.prompt.PromptService;
import com.bank.report.ai.prompt.PromptTemplate;
import com.bank.report.ai.service.AiService;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Map;

@Slf4j
@Service
public class AiServiceImpl implements AiService {

    @Autowired private PromptService promptService;
    @Autowired private ChatClient chatClient;
    @Autowired private AiAuditService auditService;

    @Override
    public ChatResult ask(String scene, String bizId, Map<String, Object> vars) {
        PromptTemplate tpl = promptService.current(scene);
        String system = tpl.renderSystem(vars);
        String user = tpl.renderUser(vars);
        return doChat(scene, bizId, system, user);
    }

    @Override
    public ChatResult askRaw(String scene, String bizId, String systemPrompt, String userPrompt) {
        return doChat(scene, bizId, systemPrompt, userPrompt);
    }

    private ChatResult doChat(String scene, String bizId, String systemPrompt, String userPrompt) {
        ChatRequest request = ChatRequest.of(scene, systemPrompt, userPrompt);
        ChatResult result = chatClient.chat(request);

        LoginUser user = UserContext.get();
        AuditRecord record = new AuditRecord();
        record.setScene(scene);
        record.setBizId(bizId);
        record.setUserId(user == null ? null : user.getUserId());
        record.setUserName(user == null ? null : (user.getRealName() != null ? user.getRealName() : user.getUsername()));
        record.setModel(result.getModel());
        record.setPromptTokens(result.getPromptTokens());
        record.setCompletionTokens(result.getCompletionTokens());
        record.setLatencyMs(result.getLatencyMs());
        record.setStatus(result.isSuccess() ? "SUCCESS" : "FAILED");
        record.setErrorMessage(result.getErrorMessage());
        record.setRequestSummary(userPrompt);
        record.setResponseSummary(result.isSuccess() ? result.getContent() : result.getErrorMessage());
        auditService.record(record);

        return result;
    }
}
