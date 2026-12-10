package com.bank.report.system.workflow.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.workflow.dto.DefinitionQuery;
import com.bank.report.system.workflow.dto.DefinitionSaveRequest;
import com.bank.report.system.workflow.entity.WfDefinition;
import com.bank.report.system.workflow.entity.WfNode;
import com.bank.report.system.workflow.entity.WfVersion;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

public interface WfDefinitionService extends IService<WfDefinition> {

    PageResult<WfDefinition> page(DefinitionQuery query);

    /** 新建定义（同时创建 V1 版本与节点） */
    String create(DefinitionSaveRequest request);

    /** 修改定义信息；节点有变化时自动发布新版本 */
    void update(DefinitionSaveRequest request);

    /** 显式发布新版本，在途实例仍使用旧版本 */
    String publish(String defId, String description);

    void toggle(String defId, String status);

    List<WfNode> nodes(String defId);

    List<WfVersion> versions(String defId);

    /** 按编码取启用的定义 */
    WfDefinition getByCode(String defCode);
}
