package com.bank.report.sys.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.constant.CommonConstants;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.common.util.CryptoUtil;
import com.bank.report.common.util.PasswordUtil;
import com.bank.report.sys.config.SecurityProperties;
import com.bank.report.sys.dto.RoleAssignRequest;
import com.bank.report.sys.dto.UserQuery;
import com.bank.report.sys.dto.UserSaveRequest;
import com.bank.report.sys.dto.UserVO;
import com.bank.report.common.api.model.SysOrg;
import com.bank.report.common.api.model.SysRole;
import com.bank.report.common.api.model.SysUser;
import com.bank.report.common.api.model.SysUserRole;
import com.bank.report.sys.mapper.SysRoleMapper;
import com.bank.report.sys.mapper.SysUserMapper;
import com.bank.report.sys.mapper.SysUserRoleMapper;
import com.bank.report.sys.service.SysOrgService;
import com.bank.report.sys.service.SysUserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 用户服务实现
 */
@Service
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    @Autowired
    private SysOrgService orgService;

    @Autowired
    private SysRoleMapper roleMapper;

    @Autowired
    private SysUserRoleMapper userRoleMapper;

    @Autowired
    private CryptoUtil cryptoUtil;

    @Autowired
    private SecurityProperties securityProperties;

    /** 用户角色变更后需要主动失效权限缓存 */
    @Autowired
    private RolePermissionResolverImpl rolePermissionResolver;

    @Override
    public PageResult<UserVO> pageUsers(UserQuery query) {
        LambdaQueryWrapper<SysUser> wrapper = Wrappers.<SysUser>lambdaQuery();
        if (StringUtils.hasText(query.getUsername())) {
            wrapper.like(SysUser::getUsername, query.getUsername());
        }
        if (StringUtils.hasText(query.getRealName())) {
            wrapper.like(SysUser::getRealName, query.getRealName());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysUser::getStatus, query.getStatus());
        }

        LoginUser current = UserContext.get();
        if (current != null && !current.isSuperAdmin()) {
            applyDataScope(wrapper, current, query);
        }

        wrapper.orderByDesc(SysUser::getCreateTime);
        Page<SysUser> page = page(new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return PageResult.of(page, this::toVO);
    }

    private void applyDataScope(LambdaQueryWrapper<SysUser> wrapper, LoginUser current, UserQuery query) {
        String scope = current.getDataScope();
        if (CommonConstants.DATA_SCOPE_ALL.equals(scope)) {
            return;
        }
        if (CommonConstants.DATA_SCOPE_SELF.equals(scope)) {
            wrapper.eq(SysUser::getId, current.getUserId());
            return;
        }
        String orgId = StringUtils.hasText(query.getOrgId()) ? query.getOrgId() : current.getOrgId();
        SysOrg org = orgService.getById(orgId);
        if (org == null) {
            wrapper.eq(SysUser::getOrgId, orgId);
            return;
        }
        if (CommonConstants.DATA_SCOPE_ORG_CHILD.equals(scope)
                && !CommonConstants.NO.equals(query.getIncludeChild())) {
            List<String> orgIds = orgService.orgIdsByPathPrefix(org.getOrgPath());
            if (orgIds.isEmpty()) {
                orgIds.add(orgId);
            }
            wrapper.in(SysUser::getOrgId, orgIds);
        } else {
            wrapper.eq(SysUser::getOrgId, orgId);
        }
    }

    @Override
    public UserVO detail(String id) {
        SysUser user = getById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND);
        }
        return toVO(user);
    }

    private UserVO toVO(SysUser user) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setOrgId(user.getOrgId());
        vo.setOrgCode(user.getOrgCode());
        SysOrg org = orgService.getById(user.getOrgId());
        vo.setOrgName(org == null ? null : org.getOrgName());
        vo.setUserType(user.getUserType());
        vo.setEmail(user.getEmail());
        vo.setMobile(CryptoUtil.mask(user.getMobile()));
        vo.setIdCardMasked(CryptoUtil.mask(cryptoUtil.decrypt(user.getIdCard())));
        vo.setStatus(user.getStatus());
        vo.setDataScope(user.getDataScope());
        vo.setLastLoginTime(user.getLastLoginTime());
        vo.setCreateTime(user.getCreateTime());

        List<String> roleNames = baseMapper.selectRoleNamesByUserId(user.getId());
        vo.setRoleNames(roleNames == null ? Collections.<String>emptyList() : roleNames);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createOrUpdate(UserSaveRequest request) {
        boolean isNew = !StringUtils.hasText(request.getId());
        if (baseMapper.countByUsername(request.getUsername(), isNew ? null : request.getId()) > 0) {
            throw new BusinessException(ResultCode.DATA_EXISTS, "用户已存在");
        }

        SysOrg org = orgService.getById(request.getOrgId());
        if (org == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "所属机构不存在");
        }

        SecurityProperties.Password policy = securityProperties.getPassword();
        if (isNew && !StringUtils.hasText(request.getPassword())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "新增用户必须设置密码");
        }
        if (StringUtils.hasText(request.getPassword())
                && !PasswordUtil.checkComplexity(request.getPassword(), policy.isComplexity(),
                policy.getMinLength(), policy.getMaxLength())) {
            throw new BusinessException(ResultCode.PASSWORD_WEAK);
        }

        SysUser user = isNew ? new SysUser() : getById(request.getId());
        if (user == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND);
        }
        user.setUsername(request.getUsername());
        user.setRealName(request.getRealName());
        user.setOrgId(request.getOrgId());
        user.setOrgCode(org.getOrgCode());
        user.setUserType(StringUtils.hasText(request.getUserType()) ? request.getUserType() : "INTERNAL");
        user.setEmail(request.getEmail());
        user.setMobile(request.getMobile());
        user.setIdCard(StringUtils.hasText(request.getIdCard()) ? cryptoUtil.encrypt(request.getIdCard()) : null);
        user.setStatus(request.getStatus() == null ? CommonConstants.STATUS_ENABLED : request.getStatus());
        user.setDataScope(StringUtils.hasText(request.getDataScope())
                ? request.getDataScope() : CommonConstants.DATA_SCOPE_ORG);
        user.setRemark(request.getRemark());
        if (StringUtils.hasText(request.getPassword())) {
            user.setPassword(PasswordUtil.encode(request.getPassword()));
            user.setPasswordUpdateTime(LocalDateTime.now());
        }
        saveOrUpdate(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(String id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "状态只能为 0 或 1");
        }
        SysUser user = getById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND);
        }
        LoginUser current = UserContext.get();
        if (status == 0 && "admin".equals(user.getUsername())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "内置管理员账号不允许停用");
        }
        if (status == 0 && current != null && current.getUserId().equals(id)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不能停用当前登录用户");
        }
        user.setStatus(status);
        updateById(user);
        rolePermissionResolver.invalidateAll();
    }

    @Override
    public List<String> lockedUserIds() {
        LambdaQueryWrapper<SysUser> wrapper = Wrappers.<SysUser>lambdaQuery()
                .gt(SysUser::getLockedUntil, LocalDateTime.now());
        LoginUser current = UserContext.get();
        if (current != null && !current.isSuperAdmin()) {
            applyDataScope(wrapper, current, new UserQuery());
        }
        return list(wrapper).stream().map(SysUser::getId).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String initPassword(String userId) {
        SysUser user = getById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND);
        }
        String rawPassword = PasswordUtil.generateRandomPassword(12);
        baseMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, userId)
                .set(SysUser::getPassword, PasswordUtil.encode(rawPassword))
                // 置空密码更新时间，下次登录强制修改密码
                .set(SysUser::getPasswordUpdateTime, null)
                .set(SysUser::getLoginFailCount, 0)
                .set(SysUser::getLockedUntil, null));
        return rawPassword;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unlock(String userId) {
        SysUser user = getById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND);
        }
        user.setLoginFailCount(0);
        updateById(user);
        clearLock(userId);
    }

    private void clearLock(String userId) {
        // MyBatis-Plus 默认更新忽略 null，必须用更新包装器显式清空锁定时间
        baseMapper.update(Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, userId)
                .set(SysUser::getLockedUntil, null));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(String id) {
        LoginUser current = UserContext.get();
        if (current != null && current.getUserId().equals(id)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不能删除当前登录用户");
        }
        SysUser user = getById(id);
        if (user != null && "admin".equals(user.getUsername())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "内置管理员账号不允许删除");
        }
        removeById(id);
        userRoleMapper.delete(Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getUserId, id));
        rolePermissionResolver.invalidateAll();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignRoles(RoleAssignRequest request) {
        if (getById(request.getUserId()) == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "用户不存在");
        }
        List<String> roleIds = request.getRoleIds() == null
                ? Collections.<String>emptyList() : request.getRoleIds();

        LoginUser current = UserContext.get();
        if (current != null && !current.isSuperAdmin()) {
            for (String roleId : roleIds) {
                SysRole role = roleMapper.selectById(roleId);
                if (role != null && CommonConstants.SUPER_ADMIN_ROLE.equals(role.getRoleCode())) {
                    throw new BusinessException(ResultCode.FORBIDDEN, "只有超级管理员可以分配超级管理员角色");
                }
            }
        }

        userRoleMapper.delete(Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getUserId, request.getUserId()));
        for (String roleId : roleIds) {
            SysUserRole relation = new SysUserRole();
            relation.setUserId(request.getUserId());
            relation.setRoleId(roleId);
            userRoleMapper.insert(relation);
        }
        // 用户换角色后有效权限立刻变化，缓存必须失效
        rolePermissionResolver.invalidateAll();
    }

    @Override
    public List<String> roleIdsOfUser(String userId) {
        List<SysUserRole> relations = userRoleMapper.selectList(
                Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getUserId, userId));
        if (relations == null || relations.isEmpty()) {
            return new ArrayList<>();
        }
        return relations.stream().map(SysUserRole::getRoleId).collect(Collectors.toList());
    }

    @Override
    public List<String> permissionCodesOfUser(String userId) {
        List<String> codes = baseMapper.selectPermissionCodesByUserId(userId);
        return codes == null ? Collections.<String>emptyList() : codes;
    }
}
