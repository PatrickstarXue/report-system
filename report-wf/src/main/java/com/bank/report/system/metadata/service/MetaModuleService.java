package com.bank.report.system.metadata.service;

import com.bank.report.system.metadata.dto.ModuleConfigVO;
import com.bank.report.system.metadata.dto.TableGenerateRequest;
import com.bank.report.system.metadata.entity.*;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

public interface MetaModuleService extends IService<MetaModule> {
    /** 保存模块，并自动初始化菜单权限与通用功能搭配 */
    void saveModule(MetaModule module);

    /** 模块完整配置（模块+模型+字段+表单+规则+模板） */
    ModuleConfigVO config(String moduleId);

    /** 发布/停用模块 */
    void publish(String moduleId, boolean publish);

    /** 根据元数据模型在目标数据层自动建表 */
    void generateTable(TableGenerateRequest request);

    List<MetaModel> models(String moduleId);
    List<MetaField> fields(String modelId);
    List<MetaForm> forms(String moduleId);
    List<MetaRule> rules(String moduleId);
    List<MetaTemplate> templates(String moduleId);
}
