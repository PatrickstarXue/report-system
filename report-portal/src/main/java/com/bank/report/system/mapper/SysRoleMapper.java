package com.bank.report.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bank.report.common.api.model.SysRole;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 角色 Mapper
 */
@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {

    @Select("SELECT permission_id FROM sys_role_permission WHERE role_id = #{roleId}")
    List<String> selectPermissionIdsByRoleId(@Param("roleId") String roleId);
}
