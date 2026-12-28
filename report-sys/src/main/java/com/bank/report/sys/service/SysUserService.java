package com.bank.report.sys.service;

import com.bank.report.common.api.PageResult;
import com.baomidou.mybatisplus.extension.service.IService;
import com.bank.report.sys.dto.RoleAssignRequest;
import com.bank.report.sys.dto.UserQuery;
import com.bank.report.sys.dto.UserSaveRequest;
import com.bank.report.sys.dto.UserVO;
import com.bank.report.common.api.model.SysUser;

import java.util.List;

/**
 * 用户服务
 */
public interface SysUserService extends IService<SysUser> {

    /** 分页查询用户（自动应用数据权限） */
    PageResult<UserVO> pageUsers(UserQuery query);

    /** 用户详情（脱敏） */
    UserVO detail(String id);

    /** 新增或更新用户 */
    void createOrUpdate(UserSaveRequest request);

    /** 启用/停用用户（停用后无法登录） */
    void updateStatus(String id, Integer status);

    /** 删除用户 */
    void deleteUser(String id);

    /** 分配用户角色 */
    void assignRoles(RoleAssignRequest request);

    /** 查询用户已分配的角色ID */
    List<String> roleIdsOfUser(String userId);

    /** 查询用户权限编码 */
    List<String> permissionCodesOfUser(String userId);

    /** 查询当前处于锁定状态的用户ID（自动应用数据权限） */
    List<String> lockedUserIds();

    /** 初始化用户密码为随机一次性强口令（下次登录需修改），并清除锁定状态，返回明文 */
    String initPassword(String userId);

    /** 解除用户账号锁定状态 */
    void unlock(String userId);
}
