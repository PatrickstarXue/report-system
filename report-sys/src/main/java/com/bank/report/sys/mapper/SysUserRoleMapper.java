package com.bank.report.sys.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bank.report.common.api.model.SysUserRole;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户角色关联 Mapper
 */
@Mapper
public interface SysUserRoleMapper extends BaseMapper<SysUserRole> {
}
