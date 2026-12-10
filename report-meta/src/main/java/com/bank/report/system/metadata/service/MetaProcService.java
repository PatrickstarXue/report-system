package com.bank.report.system.metadata.service;

import com.bank.report.system.metadata.entity.MetaProc;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

public interface MetaProcService extends IService<MetaProc> {

    /** 按模块筛选过程列表；moduleId 为空则返回全部，同时回填模块/报表展示字段 */
    List<MetaProc> listWithModule(String moduleId);

    /** 将 GBase 中已存在但未登记的过程补登记到 SYS_META_PROC，返回补登数量 */
    int syncLegacyProcs();

    /** 保存过程定义；deploy=true 时同步在 GBase 执行 DROP+CREATE */
    void saveProc(MetaProc proc, boolean deploy);

    /** 删除过程定义，同时尝试 DROP 物理存储过程 */
    void removeProc(String id);

    /** 报表生成时解析应调用的过程名：优先模型关联的过程，未关联则回退命名约定 */
    String resolveProcName(String modelId);

    /** 在 GBase 重新部署指定过程 */
    void deploy(String id);
}
