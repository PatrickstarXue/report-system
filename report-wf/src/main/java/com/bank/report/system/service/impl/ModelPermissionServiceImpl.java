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
        mapper.delete(new QueryWrapper<SysRoleModelPermission>().eq("ROLE_ID", roleId));
        if (request.getItems() == null) return;
        Set<String> seen = new HashSet<>();
        for (ModelPermissionGrantRequest.Item item : request.getItems()) {
            if (item == null || !StringUtils.hasText(item.getModelId()) || item.getActions() == null) continue;
            for (String action : item.getActions()) {
                if (!VALID_ACTIONS.contains(action)) continue;
                String key = item.getModelId() + "|" + action;
                if (!seen.add(key)) continue;
                SysRoleModelPermission p = new SysRoleModelPermission();
                p.setRoleId(roleId);
                p.setModelId(item.getModelId());
                p.setAction(action);
                p.setStatus(1);
                mapper.insert(p);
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
