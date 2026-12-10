package com.bank.report.sys.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bank.report.common.api.model.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 用户 Mapper
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {

    @Select("SELECT r.role_code FROM sys_user_role ur " +
            "JOIN sys_role r ON r.id = ur.role_id AND r.deleted = 0 AND r.status = 1 " +
            "WHERE ur.user_id = #{userId}")
    List<String> selectRoleCodesByUserId(@Param("userId") String userId);

    @Select("SELECT r.role_name FROM sys_user_role ur " +
            "JOIN sys_role r ON r.id = ur.role_id AND r.deleted = 0 " +
            "WHERE ur.user_id = #{userId}")
    List<String> selectRoleNamesByUserId(@Param("userId") String userId);

    @Select("SELECT DISTINCT p.perm_code FROM sys_user_role ur " +
            "JOIN sys_role_permission rp ON rp.role_id = ur.role_id " +
            "JOIN sys_permission p ON p.id = rp.permission_id AND p.deleted = 0 AND p.status = 1 " +
            "WHERE ur.user_id = #{userId}")
    List<String> selectPermissionCodesByUserId(@Param("userId") String userId);

    /**
     * 按角色编码批量查权限码。
     *
     * 用于「网关不透传权限头」的场景：权限码集合太大（超管 134 条）会撞
     * Tomcat 8KB 请求头上限，因此网关只传角色，由本服务按角色回查。
     * 用 role_code 而不是 role_id，是因为网关里只有 role_code（JWT 存的就是它）。
     */
    @Select("<script>" +
            "SELECT DISTINCT p.perm_code FROM sys_role r " +
            "JOIN sys_role_permission rp ON rp.role_id = r.id " +
            "JOIN sys_permission p ON p.id = rp.permission_id AND p.deleted = 0 AND p.status = 1 " +
            "WHERE r.deleted = 0 AND r.status = 1 AND r.role_code IN " +
            "<foreach collection='roleCodes' item='c' open='(' separator=',' close=')'>#{c}</foreach>" +
            "</script>")
    List<String> selectPermissionCodesByRoleCodes(@Param("roleCodes") java.util.Collection<String> roleCodes);

    /** 统计账号占用（含逻辑删除记录）：唯一约束在用户名上，不能只查未删除的 */
    @Select("<script>" +
            "SELECT COUNT(*) FROM sys_user WHERE username = #{username} " +
            "<if test='excludeId != null and excludeId != \"\"'>AND id &lt;&gt; #{excludeId}</if>" +
            "</script>")
    int countByUsername(@Param("username") String username, @Param("excludeId") String excludeId);
}
