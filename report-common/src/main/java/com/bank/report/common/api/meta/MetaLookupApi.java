package com.bank.report.common.api.meta;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 元数据配置域对外提供的只读查询契约。
 *
 * <p>设计意图与 {@code SysLookupApi} 一致：报送、校验、门户、审批、文件等业务模块
 * 都需要按 ID/模块查「报送模块、报表模型、字段定义、校验规则」。拆成独立服务后，
 * 这些数据在 report-meta 的库里，不能再直接注入 Meta*Mapper。</p>
 *
 * <p>刻意做成「批量 + 只读 + DTO」：
 *   <ul>
 *     <li>批量：避免拆服务后 N+1 的远程调用</li>
 *     <li>只读：跨服务的写操作必须走明确的业务 API</li>
 *     <li>DTO：不返回实体，避免实体字段变更波及多个服务；也避免 common 反向依赖 system 模块</li>
 *   </ul>
 * </p>
 *
 * <p>方法命名带明确语义（enabled/fieldsOfModule 等），把「deleted=0、状态过滤、排序」
 * 这些持久化细节留在实现里，调用方不再拼 QueryWrapper——否则切 Feign 时
 * QueryWrapper 没法跨服务传递，契约就白抽了。</p>
 *
 * <p>单体阶段由本地实现直连 mapper；拆出 report-meta 后换成 Feign 实现，调用方不用改。</p>
 */
public interface MetaLookupApi {

    // ---------- 报送模块 ----------

    /** 批量查模块：moduleId -> ModuleBrief */
    Map<String, ModuleBrief> modules(List<String> moduleIds);

    /** 单个模块；不存在返回 null */
    ModuleBrief module(String moduleId);

    /** 按模块编码查；不存在返回 null */
    ModuleBrief moduleByCode(String moduleCode);

    /** 启用模块（STATUS=1, DELETED=0），按 MODULE_CODE 排序 */
    List<ModuleBrief> enabledModules();

    /** 全部未删除模块（不按 STATUS 过滤），按 MODULE_CODE 排序 */
    List<ModuleBrief> allModules();

    // ---------- 报表模型 ----------

    /** 批量查模型：modelId -> ModelBrief */
    Map<String, ModelBrief> models(List<String> modelIds);

    /** 单个模型；不存在返回 null */
    ModelBrief model(String modelId);

    /** 模块下可用模型（DELETED=0, STATUS!=0），按 SORT_NO 排序 */
    List<ModelBrief> modelsOfModule(String moduleId);

    /** 模块下可生成报表的 GBase 模型（DELETED=0, STATUS=1, DATA_LAYER=GBASE），按 SORT_NO 排序 */
    List<ModelBrief> gbaseModelsOfModule(String moduleId);

    /** 模块下第一张模型（DELETED=0），按 SORT_NO 排序；用于「未指定模型时取第一张」 */
    ModelBrief firstModelOfModule(String moduleId);

    /** 按模块 + 模型编码查；不存在返回 null */
    ModelBrief modelByCode(String moduleId, String modelCode);

    /** 全部启用模型，按 MODULE_ID、SORT_NO 排序 */
    List<ModelBrief> allModels();

    // ---------- 字段定义 ----------

    /**
     * 批量查字段：modelId -> 字段列表（DELETED=0, SORT_NO 排序）。
     * 一次取回多个模型的字段，避免循环 selectById 造成 N+1。
     */
    Map<String, List<FieldBrief>> fieldsOfModels(List<String> modelIds);

    /** 单模型字段（DELETED=0, SORT_NO 排序） */
    List<FieldBrief> fieldsOfModel(String modelId);

    /** 单模型启用字段（STATUS=1, SORT_NO 排序） */
    List<FieldBrief> enabledFieldsOfModel(String modelId);

    // ---------- 校验规则 ----------

    /** 批量查规则：ruleId -> RuleBrief */
    Map<String, RuleBrief> rules(List<String> ruleIds);

    /** 单个规则；不存在返回 null */
    RuleBrief rule(String ruleId);

    /**
     * 模块下启用规则（STATUS=1, DELETED=0, PRIORITY 排序）。
     * modelId 传 null/空时只取模块级规则；传具体值时取「模块级 + 该模型级」。
     */
    List<RuleBrief> rulesOfModule(String moduleId, String modelId);

    // ---------- DTO ----------

    /** 报送模块简要信息（字段覆盖 MetaModule，保持调用方行为不变） */
    @Data
    class ModuleBrief {
        private String id;
        private String moduleCode;
        private String moduleName;
        private String shortName;
        private String regulator;
        private String regBasis;
        private String reportCycle;
        private String deadline;
        private String respRole;
        private Integer status;
        private String remark;
    }

    /** 报表模型简要信息（字段覆盖 MetaModel） */
    @Data
    class ModelBrief {
        private String id;
        private String moduleId;
        private String modelCode;
        private String modelName;
        private String tableType;
        private String tableName;
        private String parentModelId;
        private String relKey;
        private String dataLayer;
        private String partitionField;
        private String procId;
        private Integer sortNo;
        private Integer status;
        private String remark;
    }

    /** 字段定义简要信息（字段覆盖 MetaField） */
    @Data
    class FieldBrief {
        private String id;
        private String modelId;
        private String fieldCode;
        private String fieldName;
        private String dataType;
        private Integer dataLength;
        private Integer dataPrecision;
        private Integer nullable;
        private Integer primaryKeyFlg;
        private String foreignKey;
        private String dictCode;
        private String defaultValue;
        private Integer encryptFlg;
        private String maskType;
        private Integer sortNo;
        private Integer status;
        private String remark;
    }

    /** 校验规则简要信息（字段覆盖 MetaRule） */
    @Data
    class RuleBrief {
        private String id;
        private String moduleId;
        private String modelId;
        private String ruleCode;
        private String ruleName;
        private String ruleLevel;
        private String targetField;
        private String expression;
        private String errorMessage;
        private String ruleDesc;
        private String errorLevel;
        private Integer priority;
        private String scriptType;
        private String version;
        private Integer status;
        private String remark;
    }
}
