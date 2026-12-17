package com.bank.report.system.portal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bank.report.system.portal.entity.ModuleFunc;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ModuleFuncMapper extends BaseMapper<ModuleFunc> {

    /**
     * 物理删除模块下的功能搭配。
     * UK_MODULE_FUNC 为 (MODULE_ID, FUNC_ID, DELETED)，逻辑删除会与历史 DELETED=1 行冲突，
     * 因此保存配置时直接物理清空再重插当前勾选项。
     */
    @Delete("DELETE FROM SYS_MODULE_FUNC WHERE MODULE_ID = #{moduleId}")
    int hardDeleteByModuleId(@Param("moduleId") String moduleId);
}
