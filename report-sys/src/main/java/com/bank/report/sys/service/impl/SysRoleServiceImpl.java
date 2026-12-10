package com.bank.report.sys.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.constant.CommonConstants;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.sys.dto.PermissionGrantRequest;
import com.bank.report.sys.dto.RoleQuery;
import com.bank.report.sys.dto.RoleSaveRequest;
import com.bank.report.common.api.model.SysPermission;
import com.bank.report.common.api.model.SysRole;
import com.bank.report.common.api.model.SysRolePermission;
import com.bank.report.common.api.model.SysUserRole;
import com.bank.report.sys.mapper.SysPermissionMapper;
import com.bank.report.sys.mapper.SysRoleMapper;
import com.bank.report.sys.mapper.SysRolePermissionMapper;
import com.bank.report.sys.mapper.SysUserRoleMapper;
import com.bank.report.sys.service.SysRoleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 角色服务实现
 */
@Service
public class SysRoleServiceImpl extends ServiceImpl<SysRoleMapper, SysRole> implements SysRoleService {

    @Autowired
    private SysRolePermissionMapper rolePermissionMapper;

    @Autowired
    private SysUserRoleMapper userRoleMapper;

    @Autowired
    private SysPermissionMapper permissionMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** 授权/角色变更后需要主动失效权限缓存 */
    @Autowired
    private RolePermissionResolverImpl rolePermissionResolver;

    @Override
    public PageResult<SysRole> pageRoles(RoleQuery query) {
        LambdaQueryWrapper<SysRole> wrapper = Wrappers.<SysRole>lambdaQuery();
        if (StringUtils.hasText(query.getRoleCode())) {
            wrapper.like(SysRole::getRoleCode, query.getRoleCode());
        }
        if (StringUtils.hasText(query.getRoleName())) {
            wrapper.like(SysRole::getRoleName, query.getRoleName());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysRole::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(SysRole::getRoleCode);
        return PageResult.of(page(new Page<>(query.getPageNum(), query.getPageSize()), wrapper));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createOrUpdate(RoleSaveRequest request) {
        boolean isNew = !StringUtils.hasText(request.getId());
        SysRole exists = getOne(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getRoleCode, request.getRoleCode())
                .ne(!isNew, SysRole::getId, request.getId()));
        if (exists != null) {
            throw new BusinessException(ResultCode.DATA_EXISTS, "角色编码已存在");
        }
        if (!isNew && CommonConstants.SUPER_ADMIN_ROLE.equals(request.getRoleCode())) {
            SysRole old = getById(request.getId());
            if (old != null && !CommonConstants.SUPER_ADMIN_ROLE.equals(old.getRoleCode())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "不允许将普通角色改为超级管理员");
            }
        }

        SysRole role = isNew ? new SysRole() : getById(request.getId());
        if (role == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND);
        }
        role.setRoleCode(request.getRoleCode());
        role.setRoleName(request.getRoleName());
        role.setRoleType(StringUtils.hasText(request.getRoleType()) ? request.getRoleType() : "BUSINESS");
        role.setDataScope(StringUtils.hasText(request.getDataScope())
                ? request.getDataScope() : CommonConstants.DATA_SCOPE_ORG);
        role.setStatus(request.getStatus() == null ? CommonConstants.STATUS_ENABLED : request.getStatus());
        role.setRemark(request.getRemark());
        saveOrUpdate(role);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRole(String id) {
        SysRole role = getById(id);
        if (role == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND);
        }
        if (CommonConstants.SUPER_ADMIN_ROLE.equals(role.getRoleCode())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "超级管理员角色不允许删除");
        }
        long userCount = userRoleMapper.selectCount(
                Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getRoleId, id));
        if (userCount > 0) {
            throw new BusinessException(ResultCode.ROLE_HAS_USER);
        }
        removeById(id);
        rolePermissionMapper.delete(Wrappers.<SysRolePermission>lambdaQuery()
                .eq(SysRolePermission::getRoleId, id));
        // 级联清理表级权限
        jdbcTemplate.update("DELETE FROM sys_role_model_permission WHERE ROLE_ID = ?", id);
        // 角色被删，其权限缓存必须立刻失效，否则已登录用户还带着旧权限
        rolePermissionResolver.invalidateAll();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void grantPermissions(PermissionGrantRequest request) {
        if (getById(request.getRoleId()) == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "角色不存在");
        }
        List<String> permissionIds = request.getPermissionIds() == null
                ? Collections.<String>emptyList() : request.getPermissionIds();
        Set<String> requested = new LinkedHashSet<>(permissionIds);
        List<SysPermission> granted = new ArrayList<>();
        if (!requested.isEmpty()) {
            granted = permissionMapper.selectList(Wrappers.<SysPermission>lambdaQuery()
                    .in(SysPermission::getId, requested));
            if (granted.size() != requested.size()) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "存在无效权限ID");
            }
        }

        // 模块级功能权限（func:<模块CODE>:<功能CODE>）作为模块子节点逐项授权：
        // 前端勾选模块时会自动带上其下全部功能节点，只勾部分子节点则仅保存所勾功能。
        // 不再无条件把全局 menu:function:* 全部塞给角色，实现"整模块授权 / 部分功能授权"两种粒度。
        Set<String> finalIds = new LinkedHashSet<>(requested);

        rolePermissionMapper.delete(Wrappers.<SysRolePermission>lambdaQuery()
                .eq(SysRolePermission::getRoleId, request.getRoleId()));
        for (String permissionId : finalIds) {
            SysRolePermission relation = new SysRolePermission();
            relation.setRoleId(request.getRoleId());
            relation.setPermissionId(permissionId);
            rolePermissionMapper.insert(relation);
        }
        // 授权变更必须立刻清缓存：否则管理员改完权限，用户要等 TTL（5 分钟）才生效，
        // 联调或演示现场会以为没保存成功。这是本缓存唯一的主动失效点。
        rolePermissionResolver.invalidateAll();
    }

    @Override
    public List<String> permissionIdsOfRole(String roleId) {
        return baseMapper.selectPermissionIdsByRoleId(roleId);
    }
}
