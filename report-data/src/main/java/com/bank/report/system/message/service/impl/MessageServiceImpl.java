package com.bank.report.system.message.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.message.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

/** 站内消息中心服务实现（JdbcTemplate 直写，避免依赖逻辑删除填充） */
@Service
public class MessageServiceImpl implements MessageService {

    @Autowired private JdbcTemplate jdbcTemplate;

    private static final RowMapper<Map<String, Object>> ROW_MAPPER = (rs, i) -> {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getString("ID"));
        m.put("category", rs.getString("CATEGORY"));
        m.put("msgType", rs.getString("MSG_TYPE"));
        m.put("title", rs.getString("TITLE"));
        m.put("content", rs.getString("CONTENT"));
        m.put("bizId", rs.getString("BIZ_ID"));
        m.put("moduleId", rs.getString("MODULE_ID"));
        m.put("moduleName", rs.getString("MODULE_NAME"));
        m.put("linkUrl", rs.getString("LINK_URL"));
        m.put("readFlag", rs.getInt("READ_FLAG"));
        Timestamp t = rs.getTimestamp("CREATE_TIME");
        m.put("createTime", t == null ? null : t.toLocalDateTime());
        return m;
    };

    @Override
    public PageResult<Map<String, Object>> page(Integer pageNum, Integer pageSize, String msgType, boolean unreadOnly) {
        int pn = pageNum == null || pageNum <= 0 ? 1 : pageNum;
        int ps = pageSize == null || pageSize <= 0 ? 10 : Math.min(pageSize, 100);
        LoginUser user = UserContext.get();
        if (user == null) return PageResult.of(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(pn, ps));
        StringBuilder where = new StringBuilder(" RECEIVER_ID = ? AND DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        args.add(user.getUserId());
        if (StringUtils.hasText(msgType)) {
            where.append(" AND MSG_TYPE = ? ");
            args.add(msgType);
        }
        if (unreadOnly) where.append(" AND READ_FLAG = 0 ");
        Long totalObj = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SYS_MESSAGE WHERE " + where, Long.class, args.toArray());
        long total = totalObj == null ? 0 : totalObj;
        long offset = (long) (pn - 1) * ps;
        String sql = "SELECT * FROM SYS_MESSAGE WHERE " + where
                + " ORDER BY CREATE_TIME DESC LIMIT " + ps + " OFFSET " + offset;
        List<Map<String, Object>> records = jdbcTemplate.query(sql, ROW_MAPPER, args.toArray());
        enrichTodoDone(records, user.getUserId());
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<Map<String, Object>> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(pn, ps, total);
        page.setRecords(records);
        return PageResult.of(page);
    }

    @Override
    public int delete(Collection<String> ids) {
        LoginUser user = UserContext.get();
        if (user == null || ids == null || ids.isEmpty()) return 0;
        int n = 0;
        for (String id : ids) {
            if (StringUtils.hasText(id)) {
                n += jdbcTemplate.update("UPDATE SYS_MESSAGE SET DELETED = 1 WHERE ID = ? AND RECEIVER_ID = ?", id, user.getUserId());
            }
        }
        return n;
    }

    @Override
    public int unreadCount() {
        LoginUser user = UserContext.get();
        if (user == null) return 0;
        Long n = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SYS_MESSAGE WHERE RECEIVER_ID = ? AND READ_FLAG = 0 AND DELETED = 0",
                Long.class, user.getUserId());
        return n == null ? 0 : n.intValue();
    }

    @Override
    public void markRead(String messageId) {
        LoginUser user = UserContext.get();
        if (user == null || !StringUtils.hasText(messageId)) return;
        jdbcTemplate.update("UPDATE SYS_MESSAGE SET READ_FLAG = 1 WHERE ID = ? AND RECEIVER_ID = ?",
                messageId, user.getUserId());
    }

    @Override
    public int markAllRead() {
        LoginUser user = UserContext.get();
        if (user == null) return 0;
        return jdbcTemplate.update("UPDATE SYS_MESSAGE SET READ_FLAG = 1 WHERE RECEIVER_ID = ? AND READ_FLAG = 0 AND DELETED = 0",
                user.getUserId());
    }

    /** 待办送达消息：关联实例中该用户已无 PENDING 任务时标记为已办 */
    private void enrichTodoDone(List<Map<String, Object>> records, String userId) {
        Set<String> bizIds = new LinkedHashSet<>();
        for (Map<String, Object> m : records) {
            Object bizId = m.get("bizId");
            if ("TODO_ARRIVE".equals(m.get("category")) && bizId instanceof String && StringUtils.hasText((String) bizId)) {
                bizIds.add((String) bizId);
            } else {
                m.put("todoDone", false);
            }
        }
        if (bizIds.isEmpty()) return;
        List<String> ids = new ArrayList<>(bizIds);
        String marks = String.join(",", Collections.nCopies(ids.size(), "?"));
        List<Map<String, Object>> instRows = jdbcTemplate.queryForList(
                "SELECT ID, BIZ_ID, CREATE_TIME FROM SYS_WF_INSTANCE WHERE BIZ_TYPE = 'REPORT_GENERATION' AND BIZ_ID IN (" + marks + ")",
                ids.toArray());
        Map<String, Map<String, Object>> latestByBiz = new HashMap<>();
        for (Map<String, Object> row : instRows) {
            Object biz = row.get("BIZ_ID");
            if (!(biz instanceof String)) continue;
            Map<String, Object> prev = latestByBiz.get(biz);
            if (prev == null || compareInstance(row, prev) > 0) latestByBiz.put((String) biz, row);
        }
        Set<String> instIds = new HashSet<>();
        for (Map<String, Object> inst : latestByBiz.values()) {
            Object id = inst.get("ID");
            if (id != null) instIds.add(String.valueOf(id));
        }
        Map<String, Set<String>> statusesByInst = new HashMap<>();
        if (!instIds.isEmpty()) {
            List<String> instIdList = new ArrayList<>(instIds);
            String taskMarks = String.join(",", Collections.nCopies(instIdList.size(), "?"));
            List<Object> taskArgs = new ArrayList<>();
            taskArgs.add(userId);
            taskArgs.addAll(instIdList);
            List<Map<String, Object>> taskRows = jdbcTemplate.queryForList(
                    "SELECT INSTANCE_ID, STATUS FROM SYS_WF_TASK WHERE ASSIGNEE_ID = ? AND INSTANCE_ID IN (" + taskMarks + ")",
                    taskArgs.toArray());
            for (Map<String, Object> task : taskRows) {
                Object instId = task.get("INSTANCE_ID");
                Object status = task.get("STATUS");
                if (instId == null || status == null) continue;
                statusesByInst.computeIfAbsent(String.valueOf(instId), k -> new HashSet<>()).add(String.valueOf(status));
            }
        }
        for (Map<String, Object> m : records) {
            boolean done = false;
            Object bizId = m.get("bizId");
            if ("TODO_ARRIVE".equals(m.get("category")) && bizId instanceof String) {
                Map<String, Object> inst = latestByBiz.get(bizId);
                if (inst != null) {
                    LocalDateTime instTime = (LocalDateTime) timeOf(inst.get("CREATE_TIME"));
                    LocalDateTime msgTime = (LocalDateTime) timeOf(m.get("createTime"));
                    boolean beforeMessage = instTime == null || msgTime == null || !instTime.isAfter(msgTime);
                    if (beforeMessage) {
                        Object instId = inst.get("ID");
                        Set<String> statuses = instId == null ? null : statusesByInst.get(String.valueOf(instId));
                        done = statuses != null && !statuses.isEmpty() && !statuses.contains("PENDING");
                    }
                }
            }
            m.put("todoDone", done);
        }
    }

    private static Object timeOf(Object v) {
        if (v instanceof Timestamp) return ((Timestamp) v).toLocalDateTime();
        if (v instanceof LocalDateTime) return v;
        return null;
    }

    private static int compareInstance(Map<String, Object> a, Map<String, Object> b) {
        Object ta = timeOf(a.get("CREATE_TIME"));
        Object tb = timeOf(b.get("CREATE_TIME"));
        if (ta instanceof LocalDateTime && tb instanceof LocalDateTime) {
            int c = ((LocalDateTime) ta).compareTo((LocalDateTime) tb);
            if (c != 0) return c;
        }
        String ia = String.valueOf(a.get("ID"));
        String ib = String.valueOf(b.get("ID"));
        return ia.compareTo(ib);
    }

    @Override
    public void push(String receiverId, String receiverName, String category, String title, String content, String bizId, String linkUrl,
                     String moduleId, String moduleName) {
        if (!StringUtils.hasText(receiverId)) return;
        jdbcTemplate.update("INSERT INTO SYS_MESSAGE (ID, RECEIVER_ID, RECEIVER_NAME, MSG_TYPE, CATEGORY, TITLE, CONTENT, BIZ_ID, MODULE_ID, MODULE_NAME, LINK_URL, READ_FLAG, CREATE_BY, CREATE_TIME, DELETED) "
                        + "VALUES (SYS_GUID(), ?, ?, 'SITE', ?, ?, ?, ?, ?, ?, ?, 0, ?, CURRENT_TIMESTAMP, 0)",
                receiverId, receiverName, category, title, content, bizId, moduleId, moduleName, linkUrl, receiverId);
    }

    @Override
    public void pushMany(Collection<String> receiverIds, String category, String title, String content, String bizId, String linkUrl,
                         String moduleId, String moduleName) {
        if (receiverIds == null || receiverIds.isEmpty()) return;
        for (String id : receiverIds) push(id, null, category, title, content, bizId, linkUrl, moduleId, moduleName);
    }
}
