package com.bank.report.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bank.report.common.api.model.SysPermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 权限 Mapper
 */
@Mapper
public interface SysPermissionMapper extends BaseMapper<SysPermission> {

    /** 复活被逻辑删除的权限（唯一键含 PERM_CODE，软删记录仍占位，不能直接重新 insert） */
    @Update("UPDATE SYS_PERMISSION SET DELETED = 0, STATUS = 1 WHERE PERM_CODE = #{permCode} AND DELETED = 1")
    int reviveDeleted(@Param("permCode") String permCode);
}
