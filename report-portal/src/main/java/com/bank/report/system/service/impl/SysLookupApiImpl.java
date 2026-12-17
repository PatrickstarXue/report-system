package com.bank.report.system.service.impl;

import com.bank.report.common.api.auth.SysLookupApi;
import com.bank.report.common.api.model.SysOrg;
import com.bank.report.common.api.model.SysPermission;
import com.bank.report.common.api.model.SysRolePermission;
import com.bank.report.common.api.model.SysRole;
import com.bank.report.common.api.model.SysUser;
import com.bank.report.common.api.model.SysUserRole;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.bank.report.system.mapper.SysOrgMapper;
import com.bank.report.system.mapper.SysRoleMapper;
import com.bank.report.system.mapper.SysUserMapper;
import com.bank.report.system.mapper.SysUserRoleMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 系统基础信息查询的本地实现（单体阶段）。
 *
 * 为什么所有方法都要做「空集合早返回」：
 * MyBatis-Plus 的 selectBatchIds / in() 传空集合时，有的版本会拼出
 * `IN ()` 导致 SQL 语法错误，有的版本会返回全表。两者都是事故，
 * 所以入口统一拦掉，不依赖底层行为。
 *
 * 等 report-sys 独立部署后，本类会被 Feign 客户端实现替换，
 * 调用方（审批、报送、门户）不需要任何改动。
 */
@Service
public class SysLookupApiImpl implements SysLookupApi {

    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final com.bank.report.system.mapper.SysPermissionMapper permissionMapper;
    private final com.bank.report.system.mapper.SysRolePermissionMapper rolePermissionMapper;
    private final RolePermissionResolverImpl rolePermissionResolver;

    public SysLookupApiImpl(SysUserMapper userMapper, SysOrgMapper orgMapper,
                            SysRoleMapper roleMapper, SysUserRoleMapper userRoleMapper,
                            com.bank.report.system.mapper.SysPermissionMapper permissionMapper,
                            com.bank.report.system.mapper.SysRolePermissionMapper rolePermissionMapper,
                            RolePermissionResolverImpl rolePermissionResolver) {
        this.userMapper = userMapper;
        this.orgMapper = orgMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.permissionMapper = permissionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.rolePermissionResolver = rolePermissionResolver;
    }

    @Override
    public Map<String, String> userNames(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> result = new HashMap<>(userIds.size());
        for (SysUser u : userMapper.selectBatchIds(new LinkedHashSet<>(userIds))) {
            result.put(u.getId(), displayName(u));
        }
        return result;
    }

    @Override
    public Map<String, UserBrief> users(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, UserBrief> result = new HashMap<>(userIds.size());
        for (SysUser u : userMapper.selectBatchIds(new LinkedHashSet<>(userIds))) {
            result.put(u.getId(), toBrief(u));
        }
        return result;
    }

    @Override
    public Map<String, String> userOrgIds(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> result = new HashMap<>(userIds.size());
        for (SysUser u : userMapper.selectBatchIds(new LinkedHashSet<>(userIds))) {
            if (StringUtils.hasText(u.getOrgId())) {
                result.put(u.getId(), u.getOrgId());
            }
        }
        return result;
    }

    @Override
    public UserBrief getUser(String userId) {
        if (!StringUtils.hasText(userId)) {
            return null;
        }
        SysUser u = userMapper.selectById(userId);
        return u == null ? null : toBrief(u);
    }

    @Override
    public Map<String, String> orgNames(List<String> orgIds) {
        if (orgIds == null || orgIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> result = new HashMap<>(orgIds.size());
        for (SysOrg o : orgMapper.selectBatchIds(new LinkedHashSet<>(orgIds))) {
            result.put(o.getId(), o.getOrgName());
        }
        return result;
    }

    @Override
    public OrgBrief getOrg(String orgId) {
        if (!StringUtils.hasText(orgId)) {
            return null;
        }
        SysOrg o = orgMapper.selectById(orgId);
        if (o == null) {
            return null;
        }
        OrgBrief brief = new OrgBrief();
        brief.setOrgId(o.getId());
        brief.setOrgCode(o.getOrgCode());
        brief.setOrgName(o.getOrgName());
        brief.setParentId(o.getParentId());
        return brief;
    }

    @Override
    public List<String> userIdsOfRoles(List<String> roleCodes) {
        return new ArrayList<>(userIdSetOfRoles(roleCodes));
    }

    @Override
    public Set<String> userIdSetOfRoles(List<String> roleCodes) {
        if (roleCodes == null || roleCodes.isEmpty()) {
            return Collections.emptySet();
        }
        // 角色码 -> 角色ID
        List<SysRole> roles = roleMapper.selectList(
                new QueryWrapper<SysRole>().in("ROLE_CODE", roleCodes));
        if (roles.isEmpty()) {
            return Collections.emptySet();
        }
        List<String> roleIds = new ArrayList<>(roles.size());
        for (SysRole r : roles) {
            roleIds.add(r.getId());
        }
        // 角色ID -> 用户ID
        Set<String> userIds = new HashSet<>();
        for (SysUserRole link : userRoleMapper.selectList(
                new QueryWrapper<SysUserRole>().in("ROLE_ID", roleIds))) {
            if (StringUtils.hasText(link.getUserId())) {
                userIds.add(link.getUserId());
            }
        }
        return userIds;
    }

    @Override
    public List<PermBrief> visiblePermissions(List<String> excludeCodes) {
        QueryWrapper<SysPermission> qw = new QueryWrapper<SysPermission>()
                .eq("STATUS", 1).eq("VISIBLE_FLAG", 1).eq("DELETED", 0)
                .orderByAsc("SORT_NO");
        if (excludeCodes != null && !excludeCodes.isEmpty()) {
            qw.notIn("PERM_CODE", excludeCodes);
        }
        List<PermBrief> result = new ArrayList<>();
        for (SysPermission p : permissionMapper.selectList(qw)) {
            PermBrief b = new PermBrief();
            b.setId(p.getId());
            b.setParentId(p.getParentId());
            b.setPermCode(p.getPermCode());
            b.setPermName(p.getPermName());
            b.setPermType(p.getPermType());
            b.setMenuPath(p.getMenuPath());
            b.setComponentPath(p.getComponentPath());
            b.setIcon(p.getIcon());
            b.setSortNo(p.getSortNo());
            result.add(b);
        }
        return result;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public String ensurePermission(PermSpec spec) {
        if (spec == null || !StringUtils.hasText(spec.getPermCode())) {
            throw new IllegalArgumentException("权限编码不能为空");
        }
        SysPermission perm = permissionMapper.selectOne(Wrappers.<SysPermission>query()
                .eq("PERM_CODE", spec.getPermCode()).last("LIMIT 1"));
        if (perm == null) {
            // 先尝试复活被逻辑删除的同编码权限：菜单取消勾选后再重新启用时，
            // 软删记录仍占用 UK_SYS_PERM_CODE，直接 insert 会唯一键冲突。
            if (permissionMapper.reviveDeleted(spec.getPermCode()) > 0) {
                perm = permissionMapper.selectOne(Wrappers.<SysPermission>query()
                        .eq("PERM_CODE", spec.getPermCode()).last("LIMIT 1"));
            }
        }
        if (perm == null) {
            perm = new SysPermission();
            perm.setParentId(spec.getParentId());
            perm.setPermCode(spec.getPermCode());
            perm.setPermName(spec.getPermName());
            perm.setPermType(spec.getPermType());
            perm.setMenuPath(spec.getMenuPath());
            perm.setIcon(spec.getIcon());
            perm.setSortNo(spec.getSortNo());
            perm.setVisibleFlag(spec.getVisibleFlag() == null ? 1 : spec.getVisibleFlag());
            perm.setStatus(spec.getStatus() == null ? 1 : spec.getStatus());
            permissionMapper.insert(perm);
        } else {
            // 已存在只更新变化字段；parentId 不动，避免把人工调整过的挂载位置改回去
            perm.setPermName(spec.getPermName());
            if (spec.getSortNo() != null) {
                perm.setSortNo(spec.getSortNo());
            }
            if (spec.getStatus() != null) {
                perm.setStatus(spec.getStatus());
            }
            if (spec.getVisibleFlag() != null) {
                perm.setVisibleFlag(spec.getVisibleFlag());
            }
            permissionMapper.updateById(perm);
        }

        // 保证超管拥有该权限，否则超管看不到自己刚配出来的模块
        Long granted = rolePermissionMapper.selectCount(Wrappers.<SysRolePermission>query()
                .eq("ROLE_ID", SUPER_ADMIN_ROLE_ID).eq("PERMISSION_ID", perm.getId()));
        if (granted == null || granted == 0L) {
            SysRolePermission rp = new SysRolePermission();
            rp.setRoleId(SUPER_ADMIN_ROLE_ID);
            rp.setPermissionId(perm.getId());
            rolePermissionMapper.insert(rp);
            // 新建模块会自动给超管补 func 权限；不提效缓存的话，
            // 超管刷新页面仍看不到新模块的功能入口，得等 5 分钟。
            rolePermissionResolver.invalidateAll();
        }
        return perm.getId();
    }

    /** 超级管理员角色 ID，与初始化脚本 01_sys_init_dm8.sql 保持一致 */
    private static final String SUPER_ADMIN_ROLE_ID = "1";

    /** 展示名优先用真实姓名，没有才退回登录账号 */
    private String displayName(SysUser u) {
        return StringUtils.hasText(u.getRealName()) ? u.getRealName() : u.getUsername();
    }

    private UserBrief toBrief(SysUser u) {
        UserBrief brief = new UserBrief();
        brief.setUserId(u.getId());
        brief.setUsername(u.getUsername());
        brief.setRealName(u.getRealName());
        brief.setOrgId(u.getOrgId());
        brief.setOrgCode(u.getOrgCode());
        return brief;
    }
}
