package com.bank.report.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.dto.ModelPermissionGrantRequest;
import com.bank.report.system.dto.ModelPermissionVO;
import com.bank.report.common.api.model.SysRoleModelPermission;
import com.bank.report.system.mapper.SysRoleModelPermissionMapper;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.system.service.ModelPermissionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 表级权限服务实现
 */
@Service
public class ModelPermissionServiceImpl implements ModelPermissionService {

    public static final String ACTION_GENERATE = "GENERATE";
    public static final String ACTION_FILL = "FILL";
    public static final String ACTION_QUERY = "QUERY";
    public static final String ACTION_APPROVE = "APPROVE";
    private static final Set<String> VALID_ACTIONS = new HashSet<>(
            Arrays.asList(ACTION_GENERATE, ACTION_FILL, ACTION_QUERY, ACTION_APPROVE));

    @Autowired private SysRoleModelPermissionMapper mapper;
    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    public List<ModelPermissionVO> listOfRole(String roleId) {
        Map<String, List<String>> granted = new HashMap<>();
        if (StringUtils.hasText(roleId)) {
            for (SysRoleModelPermission p : mapper.selectList(new QueryWrapper<SysRoleModelPermission>()
                    .eq("ROLE_ID", roleId).eq("STATUS", 1))) {
                granted.computeIfAbsent(p.getModelId(), k -> new ArrayList<>()).add(p.getAction());
            }
        }
        Map<String, String> moduleNames = new HashMap<>();
        for (MetaLookupApi.ModuleBrief m : metaLookupApi.allModules()) {
            moduleNames.put(m.getId(), m.getModuleName());
        }

        List<ModelPermissionVO> result = new ArrayList<>();
        // 契约一次性取回并按 MODULE_ID、SORT_NO 排好序，调用方不再拼 QueryWrapper
        for (MetaLookupApi.ModelBrief model : metaLookupApi.allModels()) {
            ModelPermissionVO vo = new ModelPermissionVO();
            vo.setModelId(model.getId());
            vo.setModelCode(model.getModelCode());
            vo.setModelName(model.getModelName());
            vo.setModuleId(model.getModuleId());
            vo.setModuleName(moduleNames.get(model.getModuleId()));
            vo.setTableName(model.getTableName());
            vo.setActions(granted.getOrDefault(model.getId(), Collections.emptyList()));
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void grant(ModelPermissionGrantRequest request) {
        String roleId = request.getRoleId();
        if (!StringUtils.hasText(roleId)) throw new BusinessException(ResultCode.PARAM_ERROR, "角色ID不能为空");
        Set<String> oldKeys = mapper.selectList(new QueryWrapper<SysRoleModelPermission>().eq("ROLE_ID", roleId))
                .stream().map(p -> p.getModelId() + "|" + p.getAction()).collect(Collectors.toSet());
        mapper.delete(new QueryWrapper<SysRoleModelPermission>().eq("ROLE_ID", roleId));
        Set<String> newKeys = new HashSet<>();
        if (request.getItems() != null) {
            Set<String> seen = new HashSet<>();
            for (ModelPermissionGrantRequest.Item item : request.getItems()) {
                if (item == null || !StringUtils.hasText(item.getModelId()) || item.getActions() == null) continue;
                for (String action : item.getActions()) {
                    if (!VALID_ACTIONS.contains(action)) continue;
                    String key = item.getModelId() + "|" + action;
                    if (!seen.add(key)) continue;
                    newKeys.add(key);
                    SysRoleModelPermission p = new SysRoleModelPermission();
                    p.setRoleId(roleId);
                    p.setModelId(item.getModelId());
                    p.setAction(action);
                    p.setStatus(1);
                    mapper.insert(p);
                }
            }
        }
        // 新增 FILL/APPROVE 权限时，把该表已经存在的待办同步推给该角色下的用户
        backfillPendingTasks(roleId, oldKeys, newKeys);
    }

    /**
     * 角色表级权限新增 FILL/APPROVE 后，把当前 RUNNING 流程中已存在的对应节点待办复制给该角色下用户。
     * 只补当前节点仍为 PENDING 的任务；已结束流程、重复派发均跳过；不发站内消息。
     */
    private void backfillPendingTasks(String roleId, Set<String> oldKeys, Set<String> newKeys) {
        Set<String> added = new HashSet<>(newKeys);
        added.removeAll(oldKeys);
        if (added.isEmpty()) return;
        Set<String> fillModels = new HashSet<>();
        Set<String> approveModels = new HashSet<>();
        for (String key : added) {
            int idx = key.lastIndexOf('|');
            if (idx <= 0) continue;
            String modelId = key.substring(0, idx);
            String action = key.substring(idx + 1);
            if (ACTION_FILL.equals(action)) fillModels.add(modelId);
            else if (ACTION_APPROVE.equals(action)) approveModels.add(modelId);
        }
        if (fillModels.isEmpty() && approveModels.isEmpty()) return;

        List<Map<String, Object>> users = jdbcTemplate.queryForList(
                "SELECT DISTINCT u.ID AS USER_ID, u.REAL_NAME AS REAL_NAME FROM SYS_USER_ROLE ur "
                        + "JOIN SYS_USER u ON u.ID = ur.USER_ID AND u.STATUS = 1 AND u.DELETED = 0 "
                        + "JOIN SYS_ROLE r ON r.ID = ur.ROLE_ID AND r.STATUS = 1 AND r.DELETED = 0 "
                        + "WHERE ur.ROLE_ID = ?", roleId);
        if (users == null || users.isEmpty()) return;

        List<Map<String, Object>> pendings = jdbcTemplate.queryForList(
                "SELECT t.INSTANCE_ID, t.NODE_ID, t.NODE_CODE, t.NODE_NAME, t.SORT_NO, i.BIZ_ID "
                        + "FROM SYS_WF_TASK t JOIN SYS_WF_INSTANCE i ON i.ID = t.INSTANCE_ID "
                        + "WHERE i.STATUS = 'RUNNING' AND i.BIZ_TYPE = 'REPORT_GENERATION' "
                        + "AND t.STATUS = 'PENDING' AND t.DELETED = 0");
        if (pendings == null || pendings.isEmpty()) return;

        Set<String> existing = new HashSet<>();
        List<Map<String, Object>> allTasks = jdbcTemplate.queryForList(
                "SELECT INSTANCE_ID, NODE_ID, ASSIGNEE_ID FROM SYS_WF_TASK "
                        + "WHERE DELETED = 0 AND ASSIGNEE_ID IS NOT NULL");
        for (Map<String, Object> t : allTasks) {
            existing.add(String.valueOf(t.get("INSTANCE_ID")) + "|"
                    + String.valueOf(t.get("NODE_ID")) + "|" + String.valueOf(t.get("ASSIGNEE_ID")));
        }

        java.sql.Timestamp now = java.sql.Timestamp.valueOf(java.time.LocalDateTime.now());
        for (Map<String, Object> user : users) {
            String userId = String.valueOf(user.get("USER_ID"));
            String realName = user.get("REAL_NAME") == null ? "" : String.valueOf(user.get("REAL_NAME"));
            for (Map<String, Object> task : pendings) {
                String bizId = String.valueOf(task.get("BIZ_ID"));
                int sep = bizId.indexOf('|');
                String modelId = sep > 0 ? bizId.substring(0, sep) : bizId;
                String nodeCode = String.valueOf(task.get("NODE_CODE"));
                boolean operate = "REPORT_GENERATION_TODO".equals(nodeCode);
                boolean wanted = (operate && fillModels.contains(modelId))
                        || (!operate && approveModels.contains(modelId));
                if (!wanted) continue;
                String instanceId = String.valueOf(task.get("INSTANCE_ID"));
                String nodeId = String.valueOf(task.get("NODE_ID"));
                if (!existing.add(instanceId + "|" + nodeId + "|" + userId)) continue;
                jdbcTemplate.update(
                        "INSERT INTO SYS_WF_TASK (ID, INSTANCE_ID, NODE_ID, NODE_CODE, NODE_NAME, "
                                + "ASSIGNEE_ID, ASSIGNEE_NAME, STATUS, SORT_NO, CREATE_BY, CREATE_TIME, "
                                + "UPDATE_BY, UPDATE_TIME, DELETED) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, 'SYSTEM', ?, 'SYSTEM', ?, 0)",
                        java.util.UUID.randomUUID().toString().replace("-", ""),
                        instanceId, nodeId, nodeCode, task.get("NODE_NAME"), userId, realName,
                        task.get("SORT_NO") == null ? 0 : task.get("SORT_NO"), now, now);
            }
        }
    }

    @Override
    public boolean has(String userId, String modelId, String action) {
        if (isSuperAdminById(userId)) return true;
        if (!StringUtils.hasText(userId) || !StringUtils.hasText(modelId) || !VALID_ACTIONS.contains(action)) return false;
        List<String> actions = mapper.selectActionsByUserAndModel(userId, modelId);
        return actions.contains(action);
    }

    @Override
    public boolean hasCurrent(String modelId, String action) {
        LoginUser user = UserContext.get();
        if (user == null) return false;
        if (user.isSuperAdmin()) return true;
        return has(user.getUserId(), modelId, action);
    }

    @Override
    public Set<String> actionsOfUser(String userId, String modelId) {
        if (!StringUtils.hasText(userId) || !StringUtils.hasText(modelId)) return Collections.emptySet();
        if (isSuperAdminById(userId)) return new HashSet<>(VALID_ACTIONS);
        return new HashSet<>(mapper.selectActionsByUserAndModel(userId, modelId));
    }

    @Override
    public Set<String> myPermittedModelIds() {
        LoginUser user = UserContext.get();
        if (user == null) return Collections.emptySet();
        Set<String> allIds = metaLookupApi.allModels().stream()
                .map(MetaLookupApi.ModelBrief::getId).collect(Collectors.toSet());
        if (user.isSuperAdmin()) return allIds;
        Set<String> granted = new HashSet<>(mapper.selectModelIdsByUser(user.getUserId()));
        granted.retainAll(allIds);
        return granted;
    }

    @Override
    public Set<String> myPermittedModelIds(String action) {
        LoginUser user = UserContext.get();
        if (user == null) return Collections.emptySet();
        Set<String> allIds = metaLookupApi.allModels().stream()
                .map(MetaLookupApi.ModelBrief::getId).collect(Collectors.toSet());
        if (user.isSuperAdmin()) return allIds;
        if (!StringUtils.hasText(action)) return myPermittedModelIds();
        Set<String> granted = new HashSet<>(jdbcTemplate.queryForList(
                "SELECT DISTINCT rm.MODEL_ID FROM sys_user_role ur "
                        + "JOIN sys_role r ON r.ID = ur.ROLE_ID AND r.STATUS = 1 AND r.DELETED = 0 "
                        + "JOIN sys_role_model_permission rm ON rm.ROLE_ID = ur.ROLE_ID "
                        + " AND rm.STATUS = 1 AND rm.DELETED = 0 AND rm.ACTION = ? "
                        + "WHERE ur.USER_ID = ?", String.class, action, user.getUserId()));
        granted.retainAll(allIds);
        return granted;
    }

    @Override
    public Set<String> approverUserIds(String modelId) {
        Set<String> result = new LinkedHashSet<>();
        jdbcTemplate.query("SELECT DISTINCT ur.USER_ID AS USER_ID FROM sys_user_role ur "
                        + "JOIN sys_role r ON r.ID = ur.ROLE_ID AND r.STATUS = 1 AND r.DELETED = 0 "
                        + "JOIN sys_role_model_permission rm ON rm.ROLE_ID = ur.ROLE_ID "
                        + " AND rm.MODEL_ID = ? AND rm.ACTION = 'APPROVE' AND rm.STATUS = 1 AND rm.DELETED = 0 "
                        + "JOIN sys_user u ON u.ID = ur.USER_ID AND u.STATUS = 1 AND u.DELETED = 0",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    result.add(rs.getString("USER_ID"));
                }, modelId);
        return result;
    }

    @Override
    public Set<String> fillerUserIds(String modelId) {
        Set<String> result = new LinkedHashSet<>();
        jdbcTemplate.query("SELECT DISTINCT ur.USER_ID AS USER_ID FROM sys_user_role ur "
                        + "JOIN sys_role r ON r.ID = ur.ROLE_ID AND r.STATUS = 1 AND r.DELETED = 0 "
                        + "JOIN sys_role_model_permission rm ON rm.ROLE_ID = ur.ROLE_ID "
                        + " AND rm.MODEL_ID = ? AND rm.ACTION = 'FILL' AND rm.STATUS = 1 AND rm.DELETED = 0 "
                        + "JOIN sys_user u ON u.ID = ur.USER_ID AND u.STATUS = 1 AND u.DELETED = 0",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    result.add(rs.getString("USER_ID"));
                }, modelId);
        return result;
    }

    private boolean isSuperAdminById(String userId) {
        if (!StringUtils.hasText(userId)) return false;
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM sys_user_role ur JOIN sys_role r ON r.ID = ur.ROLE_ID "
                        + "WHERE ur.USER_ID = ? AND r.ROLE_CODE = 'SUPER_ADMIN' AND r.STATUS = 1 AND r.DELETED = 0",
                Integer.class, userId);
        return count != null && count > 0;
    }
}
