package com.bank.report.system.workflow.service;

import com.bank.report.system.workflow.dto.ModuleWfConfigSaveRequest;
import com.bank.report.system.workflow.entity.ModuleWfConfig;

import java.util.List;

/**
 * 模块自定义审批流程配置
 */
public interface ModuleWfConfigService {

    /** 某模块的审批节点配置（不含固定的经办节点） */
    List<ModuleWfConfig> list(String moduleId);

    /** 全量保存某模块的审批节点配置，并发布新的流程版本快照 */
    void save(ModuleWfConfigSaveRequest request);

    /** 为某模块创建/获取当前生效的流程版本ID（含经办节点 + 审批节点），供流程实例使用 */
    String ensureVersion(String moduleId);
}
