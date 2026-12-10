package com.bank.report.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bank.report.common.api.model.SysRoleModelPermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 角色-报表模型操作权限 Mapper
 */
@Mapper
public interface SysRoleModelPermissionMapper extends BaseMapper<SysRoleModelPermission> {

    /** 某角色的全部模型操作权限 */
    @Select("SELECT ACTION FROM sys_role_model_permission "
            + "WHERE ROLE_ID = #{roleId} AND STATUS = 1 AND DELETED = 0")
    List<String> selectActionsByRoleId(@Param("roleId") String roleId);

    /** 某角色在某模型上的操作权限 */
    @Select("SELECT ACTION FROM sys_role_model_permission "
            + "WHERE ROLE_ID = #{roleId} AND MODEL_ID = #{modelId} AND STATUS = 1 AND DELETED = 0")
    List<String> selectActions(@Param("roleId") String roleId, @Param("modelId") String modelId);

    /** 某用户在某模型上的操作权限（跨其全部角色合并） */
    @Select("SELECT DISTINCT rm.ACTION FROM sys_user_role ur "
            + "JOIN sys_role r ON r.ID = ur.ROLE_ID AND r.STATUS = 1 AND r.DELETED = 0 "
            + "JOIN sys_role_model_permission rm ON rm.ROLE_ID = ur.ROLE_ID "
            + " AND rm.MODEL_ID = #{modelId} AND rm.STATUS = 1 AND rm.DELETED = 0 "
            + "WHERE ur.USER_ID = #{userId}")
    List<String> selectActionsByUserAndModel(@Param("userId") String userId, @Param("modelId") String modelId);

    /** 某用户被授权过的全部模型ID（跨其全部角色合并，任意一种操作即算有权限） */
    @Select("SELECT DISTINCT rm.MODEL_ID FROM sys_user_role ur "
            + "JOIN sys_role r ON r.ID = ur.ROLE_ID AND r.STATUS = 1 AND r.DELETED = 0 "
            + "JOIN sys_role_model_permission rm ON rm.ROLE_ID = ur.ROLE_ID "
            + " AND rm.STATUS = 1 AND rm.DELETED = 0 "
            + "WHERE ur.USER_ID = #{userId}")
    List<String> selectModelIdsByUser(@Param("userId") String userId);
}
