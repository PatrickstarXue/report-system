package com.bank.report.ai.prompt.impl;

import com.bank.report.ai.prompt.DefaultPrompts;
import com.bank.report.ai.prompt.PromptService;
import com.bank.report.ai.prompt.PromptTemplate;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class PromptServiceImpl implements PromptService {

    /** 提示词是低频配置数据：进程内短 TTL 缓存，避免每次对话都查 SYS_AI_PROMPT */
    private static final Cache<String, PromptTemplate> PROMPT_CACHE = Caffeine.newBuilder()
            .maximumSize(64).expireAfterWrite(2, TimeUnit.MINUTES).build();

    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    public PromptTemplate current(String scene) {
        String key = StringUtils.hasText(scene) ? scene.trim() : "general";
        return PROMPT_CACHE.get(key, k -> loadCurrent(k));
    }

    private PromptTemplate loadCurrent(String scene) {
        PromptTemplate fromDb = loadFromDb(scene);
        if (fromDb != null) return fromDb;

        PromptTemplate fallback = DefaultPrompts.of(scene);
        if (fallback != null) return fallback;

        log.warn("场景 {} 未配置提示词，回退到 general", scene);
        return DefaultPrompts.of("general");
    }

    private PromptTemplate loadFromDb(String scene) {
        String sql = "SELECT SCENE, SYSTEM_PROMPT, USER_TEMPLATE, VERSION FROM ("
                + " SELECT SCENE, SYSTEM_PROMPT, USER_TEMPLATE, VERSION FROM SYS_AI_PROMPT"
                + " WHERE SCENE = ? AND STATUS = 1 AND DELETED = 0 ORDER BY VERSION DESC)"
                + " WHERE ROWNUM <= 1";
        try {
            List<PromptTemplate> list = jdbcTemplate.query(sql, (rs, i) -> {
                PromptTemplate t = new PromptTemplate();
                t.setScene(rs.getString("SCENE"));
                t.setSystemPrompt(rs.getString("SYSTEM_PROMPT"));
                t.setUserTemplate(rs.getString("USER_TEMPLATE"));
                t.setVersion(rs.getObject("VERSION") == null ? null : rs.getInt("VERSION"));
                t.setFromDb(true);
                return t;
            }, scene);
            return list.isEmpty() ? null : list.get(0);
        } catch (Exception e) {
            // 提示词表还没建或查询异常时不应影响主流程，退回内置模板
            log.warn("读取提示词失败 scene={} err={}", scene, e.getMessage());
            return null;
        }
    }
}
