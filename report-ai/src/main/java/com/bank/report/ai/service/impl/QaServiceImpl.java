package com.bank.report.ai.service.impl;

import com.bank.report.ai.dto.SceneResultVO;
import com.bank.report.ai.service.QaService;
import com.bank.report.ai.util.IdGenerator;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.sql.Timestamp;
import java.util.*;

/**
 * 知识问答。
 *
 * 检索用关键词 LIKE，不引向量库（内网部署成本高、资料量级小）；
 * 命中片段按相关度排序后截断，控制在提示词可承受范围内。
 */
@Slf4j
@Service
public class QaServiceImpl implements QaService {

    private static final String SCENE = "qa";
    /** 单个分块最大字数 */
    private static final int CHUNK_SIZE = 800;
    /** 每次检索最多带几个分块 */
    private static final int TOP_N = 6;
    /** 资料总字数上限，防止提示词过长 */
    private static final int CONTEXT_LIMIT = 6000;

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private SceneSupport support;

    @Override
    public List<Map<String, Object>> docs() {
        return jdbcTemplate.queryForList(
                "SELECT ID, DOC_NAME, DOC_TYPE, CONTENT_LEN, CHUNK_COUNT, REMARK, CREATE_BY, CREATE_TIME"
                        + " FROM SYS_AI_DOC WHERE DELETED = 0 ORDER BY CREATE_TIME DESC");
    }

    @Override
    public Map<String, Object> addDoc(String docName, String docType, String content, String remark) {
        if (!StringUtils.hasText(docName)) throw new BusinessException(ResultCode.PARAM_ERROR, "文档名称不能为空");
        if (!StringUtils.hasText(content)) throw new BusinessException(ResultCode.PARAM_ERROR, "文档内容不能为空");

        String docId = IdGenerator.next();
        List<String> chunks = split(content);
        Timestamp now = new Timestamp(System.currentTimeMillis());
        LoginUser user = UserContext.get();
        String userName = user == null ? null
                : (StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());

        jdbcTemplate.update("INSERT INTO SYS_AI_DOC (ID, DOC_NAME, DOC_TYPE, CONTENT_LEN, CHUNK_COUNT,"
                        + " STATUS, REMARK, CREATE_BY, CREATE_TIME, UPDATE_TIME, DELETED)"
                        + " VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?, ?, 0)",
                docId, docName.trim(), docType, content.length(), chunks.size(), remark, userName, now, now);

        for (int i = 0; i < chunks.size(); i++) {
            String chunk = chunks.get(i);
            jdbcTemplate.update("INSERT INTO SYS_AI_CHUNK (ID, DOC_ID, SEQ_NO, TITLE, CONTENT, KEYWORDS, CREATE_TIME)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                    IdGenerator.next(), docId, i + 1,
                    docName.trim() + " #" + (i + 1), chunk, keywordsOf(chunk), now);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("docId", docId);
        result.put("chunkCount", chunks.size());
        return result;
    }

    @Override
    public void removeDoc(String docId) {
        if (!StringUtils.hasText(docId)) return;
        Timestamp now = new Timestamp(System.currentTimeMillis());
        jdbcTemplate.update("UPDATE SYS_AI_DOC SET DELETED = 1, UPDATE_TIME = ? WHERE ID = ?", now, docId);
        jdbcTemplate.update("DELETE FROM SYS_AI_CHUNK WHERE DOC_ID = ?", docId);
    }

    @Override
    public SceneResultVO ask(String question) {
        if (!StringUtils.hasText(question)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "问题不能为空");
        }
        List<Map<String, Object>> hits = retrieve(question);
        String summary = "检索到 " + hits.size() + " 段资料";
        if (hits.isEmpty()) {
            SceneResultVO vo = new SceneResultVO();
            vo.setScene(SCENE);
            vo.setSummary(summary);
            vo.setErrorMessage("知识库中没有与该问题相关的资料，请先在「知识库文档」中补充制度或填报说明");
            return vo;
        }

        Map<String, Object> vars = new HashMap<>();
        vars.put("context", renderContext(hits));
        vars.put("question", question.trim());
        return support.runNoCache(SCENE, null, vars, summary, hits);
    }

    // ==================== 内部 ====================

    /** 关键词检索：按命中词数排序，取前 TOP_N */
    private List<Map<String, Object>> retrieve(String question) {
        List<String> words = tokenize(question);
        if (words.isEmpty()) return Collections.emptyList();

        StringBuilder sql = new StringBuilder(
                "SELECT c.ID, c.DOC_ID, c.TITLE, c.CONTENT, d.DOC_NAME FROM SYS_AI_CHUNK c"
                        + " JOIN SYS_AI_DOC d ON d.ID = c.DOC_ID AND d.DELETED = 0 WHERE ");
        List<Object> args = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            if (i > 0) sql.append(" OR ");
            sql.append("c.CONTENT LIKE ?");
            args.add("%" + words.get(i) + "%");
        }
        List<Map<String, Object>> candidates = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        if (candidates.isEmpty()) return Collections.emptyList();

        for (Map<String, Object> c : candidates) {
            String content = String.valueOf(c.get("CONTENT") == null ? "" : c.get("CONTENT"));
            int score = 0;
            for (String w : words) {
                int idx = content.indexOf(w);
                while (idx >= 0) { score++; idx = content.indexOf(w, idx + w.length()); }
            }
            c.put("SCORE", score);
        }
        candidates.sort((a, b) -> Integer.compare(toInt(b.get("SCORE")), toInt(a.get("SCORE"))));
        return candidates.size() > TOP_N ? candidates.subList(0, TOP_N) : candidates;
    }

    private String renderContext(List<Map<String, Object>> hits) {
        StringBuilder sb = new StringBuilder();
        int total = 0;
        for (Map<String, Object> h : hits) {
            String content = String.valueOf(h.get("CONTENT") == null ? "" : h.get("CONTENT"));
            if (total + content.length() > CONTEXT_LIMIT) {
                content = content.substring(0, Math.max(0, CONTEXT_LIMIT - total));
            }
            if (content.isEmpty()) break;
            sb.append("【").append(str(h.get("DOC_NAME"))).append(" / ").append(str(h.get("TITLE"))).append("】\n")
                    .append(content).append("\n\n");
            total += content.length();
        }
        return sb.toString();
    }

    /** 按空行/换行切分，合并到 CHUNK_SIZE 以内 */
    private List<String> split(String content) {
        List<String> chunks = new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        for (String para : content.replace("\r\n", "\n").split("\n+")) {
            String p = para.trim();
            if (p.isEmpty()) continue;
            if (buf.length() + p.length() + 1 > CHUNK_SIZE && buf.length() > 0) {
                chunks.add(buf.toString().trim());
                buf.setLength(0);
            }
            // 单段超长时硬切
            while (p.length() > CHUNK_SIZE) {
                chunks.add(p.substring(0, CHUNK_SIZE));
                p = p.substring(CHUNK_SIZE);
            }
            buf.append(p).append('\n');
        }
        if (buf.length() > 0) chunks.add(buf.toString().trim());
        return chunks;
    }

    /** 简易中文关键词：按标点切分 + 二元切分，避免引入分词库 */
    private List<String> tokenize(String question) {
        Set<String> words = new LinkedHashSet<>();
        String cleaned = question.replaceAll("[\\s,，。？?！!、；;：:（）()【】\\[\\]\"']+", " ").trim();
        for (String part : cleaned.split(" ")) {
            String p = part.trim();
            if (p.length() < 2) continue;
            words.add(p);
            if (p.length() > 4) {
                for (int i = 0; i + 2 <= p.length(); i++) {
                    words.add(p.substring(i, i + 2));
                }
            }
        }
        if (words.size() > 12) {
            List<String> list = new ArrayList<>(words);
            return list.subList(0, 12);
        }
        return new ArrayList<>(words);
    }

    private String keywordsOf(String chunk) {
        List<String> words = tokenize(chunk);
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (sb.length() + w.length() + 1 > 900) break;
            if (sb.length() > 0) sb.append(',');
            sb.append(w);
        }
        return sb.toString();
    }

    private static int toInt(Object o) {
        if (o == null) return 0;
        if (o instanceof Number) return ((Number) o).intValue();
        try { return Integer.parseInt(String.valueOf(o)); } catch (Exception e) { return 0; }
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
