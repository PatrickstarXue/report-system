package com.bank.report.system.metadata.service.impl;

import com.bank.report.common.api.meta.MetaLookupApi;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.bank.report.system.metadata.entity.MetaField;
import com.bank.report.system.metadata.entity.MetaModel;
import com.bank.report.system.metadata.entity.MetaModule;
import com.bank.report.system.metadata.entity.MetaRule;
import com.bank.report.system.metadata.mapper.MetaFieldMapper;
import com.bank.report.system.metadata.mapper.MetaModelMapper;
import com.bank.report.system.metadata.mapper.MetaModuleMapper;
import com.bank.report.system.metadata.mapper.MetaRuleMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * MetaLookupApi 的单体实现：直连元数据 mapper。
 *
 * <p>拆出 report-meta 后，保留本类或换成 Feign 实现均可，调用方无感。</p>
 *
 * <p>查询语义（deleted 过滤、状态过滤、排序）全部收在这里，
 * 调用方不再拼 QueryWrapper——这是契约能跨服务的前提。</p>
 */
@Service
public class MetaLookupApiImpl implements MetaLookupApi {

    @Autowired private MetaModuleMapper moduleMapper;
    @Autowired private MetaModelMapper modelMapper;
    @Autowired private MetaFieldMapper fieldMapper;
    @Autowired private MetaRuleMapper ruleMapper;

    /**
     * 元数据读多写极少：进程内短 TTL 缓存。
     * report-meta 是唯一写入方，写入后主动 clear；其它服务无写路径，靠 TTL 收敛。
     */
    private static final Cache<String, Object> LOOKUP_CACHE = Caffeine.newBuilder()
            .maximumSize(2000)
            .expireAfterWrite(60, TimeUnit.SECONDS)
            .build();

    public static void invalidateAll() {
        LOOKUP_CACHE.invalidateAll();
    }

    @SuppressWarnings("unchecked")
    private static <T> T cached(String key, Function<String, T> loader) {
        return (T) LOOKUP_CACHE.get(key, loader);
    }

    private static <T> List<T> immutable(List<T> rows) {
        return rows == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(rows));
    }

    // ==================== 报送模块 ====================

    @Override
    public Map<String, ModuleBrief> modules(List<String> moduleIds) {
        if (moduleIds == null || moduleIds.isEmpty()) return Collections.emptyMap();
        List<String> ids = distinct(moduleIds);
        List<MetaModule> rows = cached("modules:" + String.join("|", ids),
                k -> immutable(moduleMapper.selectBatchIds(ids)));
        Map<String, ModuleBrief> map = new LinkedHashMap<>();
        for (MetaModule m : rows) {
            if (m == null || (m.getDeleted() != null && m.getDeleted() == 1)) continue;
            map.put(m.getId(), toModule(m));
        }
        return map;
    }

    @Override
    public ModuleBrief module(String moduleId) {
        if (moduleId == null || moduleId.trim().isEmpty()) return null;
        String id = moduleId.trim();
        MetaModule m = cached("module:" + id, k -> moduleMapper.selectById(id));
        return (m == null || (m.getDeleted() != null && m.getDeleted() == 1)) ? null : toModule(m);
    }

    @Override
    public ModuleBrief moduleByCode(String moduleCode) {
        if (moduleCode == null || moduleCode.trim().isEmpty()) return null;
        String code = moduleCode.trim();
        MetaModule m = cached("moduleByCode:" + code, k -> moduleMapper.selectOne(new QueryWrapper<MetaModule>()
                .eq("MODULE_CODE", code).eq("DELETED", 0).last("LIMIT 1")));
        return m == null ? null : toModule(m);
    }

    @Override
    public List<ModuleBrief> enabledModules() {
        List<MetaModule> rows = cached("enabledModules", k -> immutable(moduleMapper.selectList(
                new QueryWrapper<MetaModule>().eq("STATUS", 1).eq("DELETED", 0).orderByAsc("MODULE_CODE"))));
        return rows.stream().map(MetaLookupApiImpl::toModule).collect(Collectors.toList());
    }

    @Override
    public List<ModuleBrief> allModules() {
        List<MetaModule> rows = cached("allModules", k -> immutable(moduleMapper.selectList(
                new QueryWrapper<MetaModule>().eq("DELETED", 0).orderByAsc("MODULE_CODE"))));
        return rows.stream().map(MetaLookupApiImpl::toModule).collect(Collectors.toList());
    }

    // ==================== 报表模型 ====================

    @Override
    public Map<String, ModelBrief> models(List<String> modelIds) {
        if (modelIds == null || modelIds.isEmpty()) return Collections.emptyMap();
        List<String> ids = distinct(modelIds);
        List<MetaModel> rows = cached("models:" + String.join("|", ids),
                k -> immutable(modelMapper.selectBatchIds(ids)));
        Map<String, ModelBrief> map = new LinkedHashMap<>();
        for (MetaModel m : rows) {
            if (m == null || (m.getDeleted() != null && m.getDeleted() == 1)) continue;
            map.put(m.getId(), toModel(m));
        }
        return map;
    }

    @Override
    public ModelBrief model(String modelId) {
        if (modelId == null || modelId.trim().isEmpty()) return null;
        String id = modelId.trim();
        MetaModel m = cached("model:" + id, k -> modelMapper.selectById(id));
        return (m == null || (m.getDeleted() != null && m.getDeleted() == 1)) ? null : toModel(m);
    }

    @Override
    public List<ModelBrief> modelsOfModule(String moduleId) {
        if (moduleId == null || moduleId.trim().isEmpty()) return Collections.emptyList();
        String id = moduleId.trim();
        List<MetaModel> rows = cached("modelsOfModule:" + id, k -> immutable(modelMapper.selectList(
                new QueryWrapper<MetaModel>().eq("MODULE_ID", id).eq("DELETED", 0)
                        .and(w -> w.isNull("STATUS").or().ne("STATUS", 0)).orderByAsc("SORT_NO"))));
        return rows.stream().map(MetaLookupApiImpl::toModel).collect(Collectors.toList());
    }

    @Override
    public List<ModelBrief> gbaseModelsOfModule(String moduleId) {
        if (moduleId == null || moduleId.trim().isEmpty()) return Collections.emptyList();
        String id = moduleId.trim();
        List<MetaModel> rows = cached("gbaseModelsOfModule:" + id, k -> immutable(modelMapper.selectList(
                new QueryWrapper<MetaModel>().eq("MODULE_ID", id).eq("DELETED", 0).eq("STATUS", 1)
                        .apply("UPPER(DATA_LAYER) = {0}", "GBASE").orderByAsc("SORT_NO"))));
        return rows.stream().map(MetaLookupApiImpl::toModel).collect(Collectors.toList());
    }

    @Override
    public ModelBrief firstModelOfModule(String moduleId) {
        if (moduleId == null || moduleId.trim().isEmpty()) return null;
        String id = moduleId.trim();
        MetaModel m = cached("firstModelOfModule:" + id, k -> modelMapper.selectOne(new QueryWrapper<MetaModel>()
                .eq("MODULE_ID", id).eq("DELETED", 0).orderByAsc("SORT_NO").last("LIMIT 1")));
        return m == null ? null : toModel(m);
    }

    @Override
    public ModelBrief modelByCode(String moduleId, String modelCode) {
        if (moduleId == null || modelCode == null) return null;
        String mid = moduleId.trim();
        String code = modelCode.trim();
        MetaModel m = cached("modelByCode:" + mid + "|" + code, k -> modelMapper.selectOne(
                new QueryWrapper<MetaModel>().eq("MODULE_ID", mid).eq("MODEL_CODE", code)
                        .eq("DELETED", 0).last("LIMIT 1")));
        return m == null ? null : toModel(m);
    }

    @Override
    public List<ModelBrief> allModels() {
        List<MetaModel> rows = cached("allModels", k -> immutable(modelMapper.selectList(
                new QueryWrapper<MetaModel>().eq("DELETED", 0).orderByAsc("MODULE_ID").orderByAsc("SORT_NO"))));
        return rows.stream().map(MetaLookupApiImpl::toModel).collect(Collectors.toList());
    }

    // ==================== 字段定义 ====================

    @Override
    public Map<String, List<FieldBrief>> fieldsOfModels(List<String> modelIds) {
        Map<String, List<FieldBrief>> result = new LinkedHashMap<>();
        if (modelIds == null || modelIds.isEmpty()) return result;
        List<String> ids = distinct(modelIds);
        for (String id : ids) result.put(id, new ArrayList<>());

        List<MetaField> rows = cached("fieldsOfModels:" + String.join("|", ids),
                k -> immutable(fieldMapper.selectList(new QueryWrapper<MetaField>()
                        .in("MODEL_ID", ids).eq("DELETED", 0).orderByAsc("SORT_NO"))));
        for (MetaField f : rows) {
            if (f == null || f.getModelId() == null) continue;
            result.computeIfAbsent(f.getModelId(), k -> new ArrayList<>()).add(toField(f));
        }
        return result;
    }

    @Override
    public List<FieldBrief> fieldsOfModel(String modelId) {
        if (modelId == null || modelId.trim().isEmpty()) return Collections.emptyList();
        String id = modelId.trim();
        List<MetaField> rows = cached("fieldsOfModel:" + id, k -> immutable(fieldMapper.selectList(
                new QueryWrapper<MetaField>().eq("MODEL_ID", id).eq("DELETED", 0).orderByAsc("SORT_NO"))));
        return rows.stream().map(MetaLookupApiImpl::toField).collect(Collectors.toList());
    }

    @Override
    public List<FieldBrief> enabledFieldsOfModel(String modelId) {
        if (modelId == null || modelId.trim().isEmpty()) return Collections.emptyList();
        String id = modelId.trim();
        List<MetaField> rows = cached("enabledFieldsOfModel:" + id, k -> immutable(fieldMapper.selectList(
                new QueryWrapper<MetaField>().eq("MODEL_ID", id).eq("STATUS", 1).orderByAsc("SORT_NO"))));
        return rows.stream().map(MetaLookupApiImpl::toField).collect(Collectors.toList());
    }

    // ==================== 校验规则 ====================

    @Override
    public Map<String, RuleBrief> rules(List<String> ruleIds) {
        if (ruleIds == null || ruleIds.isEmpty()) return Collections.emptyMap();
        List<String> ids = distinct(ruleIds);
        List<MetaRule> rows = cached("rules:" + String.join("|", ids),
                k -> immutable(ruleMapper.selectBatchIds(ids)));
        Map<String, RuleBrief> map = new LinkedHashMap<>();
        for (MetaRule r : rows) {
            if (r == null || (r.getDeleted() != null && r.getDeleted() == 1)) continue;
            map.put(r.getId(), toRule(r));
        }
        return map;
    }

    @Override
    public RuleBrief rule(String ruleId) {
        if (ruleId == null || ruleId.trim().isEmpty()) return null;
        String id = ruleId.trim();
        MetaRule r = cached("rule:" + id, k -> ruleMapper.selectById(id));
        return (r == null || (r.getDeleted() != null && r.getDeleted() == 1)) ? null : toRule(r);
    }

    @Override
    public List<RuleBrief> rulesOfModule(String moduleId, String modelId) {
        if (moduleId == null || moduleId.trim().isEmpty()) return Collections.emptyList();
        String mid = moduleId.trim();
        String model = modelId == null ? "" : modelId.trim();
        List<MetaRule> rows = cached("rulesOfModule:" + mid + "|" + model, k -> {
            QueryWrapper<MetaRule> w = new QueryWrapper<MetaRule>()
                    .eq("MODULE_ID", mid).eq("DELETED", 0).eq("STATUS", 1);
            if (model.isEmpty()) {
                w.and(x -> x.isNull("MODEL_ID").or().eq("MODEL_ID", ""));
            } else {
                w.and(x -> x.isNull("MODEL_ID").or().eq("MODEL_ID", "").or().eq("MODEL_ID", model));
            }
            w.orderByAsc("PRIORITY");
            return immutable(ruleMapper.selectList(w));
        });
        return rows.stream().map(MetaLookupApiImpl::toRule).collect(Collectors.toList());
    }

    // ==================== 实体 → DTO ====================

    private static ModuleBrief toModule(MetaModule m) {
        ModuleBrief d = new ModuleBrief();
        d.setId(m.getId());
        d.setModuleCode(m.getModuleCode());
        d.setModuleName(m.getModuleName());
        d.setShortName(m.getShortName());
        d.setRegulator(m.getRegulator());
        d.setRegBasis(m.getRegBasis());
        d.setReportCycle(m.getReportCycle());
        d.setDeadline(m.getDeadline());
        d.setRespRole(m.getRespRole());
        d.setStatus(m.getStatus());
        d.setRemark(m.getRemark());
        return d;
    }

    private static ModelBrief toModel(MetaModel m) {
        ModelBrief d = new ModelBrief();
        d.setId(m.getId());
        d.setModuleId(m.getModuleId());
        d.setModelCode(m.getModelCode());
        d.setModelName(m.getModelName());
        d.setTableType(m.getTableType());
        d.setTableName(m.getTableName());
        d.setParentModelId(m.getParentModelId());
        d.setRelKey(m.getRelKey());
        d.setDataLayer(m.getDataLayer());
        d.setPartitionField(m.getPartitionField());
        d.setProcId(m.getProcId());
        d.setSortNo(m.getSortNo());
        d.setStatus(m.getStatus());
        d.setRemark(m.getRemark());
        return d;
    }

    private static FieldBrief toField(MetaField f) {
        FieldBrief d = new FieldBrief();
        d.setId(f.getId());
        d.setModelId(f.getModelId());
        d.setFieldCode(f.getFieldCode());
        d.setFieldName(f.getFieldName());
        d.setDataType(f.getDataType());
        d.setDataLength(f.getDataLength());
        d.setDataPrecision(f.getDataPrecision());
        d.setNullable(f.getNullable());
        d.setPrimaryKeyFlg(f.getPrimaryKeyFlg());
        d.setForeignKey(f.getForeignKey());
        d.setDictCode(f.getDictCode());
        d.setDefaultValue(f.getDefaultValue());
        d.setEncryptFlg(f.getEncryptFlg());
        d.setMaskType(f.getMaskType());
        d.setSortNo(f.getSortNo());
        d.setStatus(f.getStatus());
        d.setRemark(f.getRemark());
        return d;
    }

    private static RuleBrief toRule(MetaRule r) {
        RuleBrief d = new RuleBrief();
        d.setId(r.getId());
        d.setModuleId(r.getModuleId());
        d.setModelId(r.getModelId());
        d.setRuleCode(r.getRuleCode());
        d.setRuleName(r.getRuleName());
        d.setRuleLevel(r.getRuleLevel());
        d.setTargetField(r.getTargetField());
        d.setExpression(r.getExpression());
        d.setErrorMessage(r.getErrorMessage());
        d.setRuleDesc(r.getRuleDesc());
        d.setErrorLevel(r.getErrorLevel());
        d.setPriority(r.getPriority());
        d.setScriptType(r.getScriptType());
        d.setVersion(r.getVersion());
        d.setStatus(r.getStatus());
        d.setRemark(r.getRemark());
        return d;
    }

    private static List<String> distinct(List<String> ids) {
        Set<String> set = new LinkedHashSet<>();
        for (String id : ids) if (id != null && !id.trim().isEmpty()) set.add(id.trim());
        return new ArrayList<>(set);
    }
}
