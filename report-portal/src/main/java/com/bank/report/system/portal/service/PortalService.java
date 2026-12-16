package com.bank.report.system.portal.service;

import com.bank.report.system.portal.dto.*;

import java.util.List;

public interface PortalService {

    /** 总地图聚合数据 */
    PortalMapVO map();

    /** 当前用户可见动态菜单 */
    List<MenuNode> myMenu();

    /** 模块工作区详情 */
    ModuleWorkbenchVO workbench(String moduleCode);

    /** 按模块ID查询工作区详情 */
    ModuleWorkbenchVO workbenchById(String moduleId);

    /** 所有模块的功能搭配（配置页用） */
    List<ModuleWorkbenchVO> moduleFunctions();

    /** 保存某模块启用的功能 */
    void saveModuleFunctions(ModuleFuncSaveRequest request);

    /** 查询占用该菜单功能的角色名（删除前提示用） */
    List<String> moduleFuncUsage(String moduleId, String funcId);

    /** 按元数据生成初始填报数据 */
    int generateInitialData(InitialDataGenerateRequest request);
}
