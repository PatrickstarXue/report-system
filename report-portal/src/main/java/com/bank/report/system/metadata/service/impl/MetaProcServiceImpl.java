package com.bank.report.system.metadata.service.impl;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.bank.report.system.metadata.entity.MetaModel;
import com.bank.report.system.metadata.entity.MetaModule;
import com.bank.report.system.metadata.entity.MetaProc;
import com.bank.report.system.metadata.mapper.MetaModelMapper;
import com.bank.report.system.metadata.mapper.MetaModuleMapper;
import com.bank.report.system.metadata.mapper.MetaProcMapper;
import com.bank.report.system.metadata.service.MetaProcService;
import com.bank.report.system.metadata.util.TableNaming;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MetaProcServiceImpl extends ServiceImpl<MetaProcMapper, MetaProc> implements MetaProcService {

    private static final Logger log = LoggerFactory.getLogger(MetaProcServiceImpl.class);
    private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,62}$");
    private static final Pattern PROC_DECL = Pattern.compile(
            "(?is)^\\s*CREATE\\s+PROCEDURE\\s+([A-Za-z][A-Za-z0-9_]*)\\b");

    @Autowired
    @Qualifier("gbaseJdbcTemplate")
    private JdbcTemplate gbaseJdbcTemplate;
    @Autowired
    private MetaModelMapper modelMapper;
    @Autowired
    private MetaModuleMapper moduleMapper;

    @Override
    public List<MetaProc> listWithModule(String moduleId) {
        boolean filtered = StringUtils.hasText(moduleId);
        List<MetaProc> procs;
        if (filtered) {
            List<MetaModel> models = modelMapper.selectList(
                    new QueryWrapper<MetaModel>().eq("MODULE_ID", moduleId.trim()));
            if (models.isEmpty()) return new ArrayList<>();
            List<String> modelIds = new ArrayList<>();
            for (MetaModel m : models) modelIds.add(m.getId());
            procs = list(new QueryWrapper<MetaProc>().in("MODEL_ID", modelIds).orderByDesc("CREATE_TIME"));
        } else {
            procs = list(new QueryWrapper<MetaProc>().orderByDesc("CREATE_TIME"));
        }
        Map<String, MetaModel> modelMap = new HashMap<>();
        for (MetaModel m : modelMapper.selectList(null)) modelMap.put(m.getId(), m);
        Map<String, MetaModule> moduleMap = new HashMap<>();
        for (MetaModule m : moduleMapper.selectList(null)) moduleMap.put(m.getId(), m);
        for (MetaProc p : procs) {
            MetaModel model = modelMap.get(p.getModelId());
            if (model == null) continue;
            p.setModelName(model.getModelName());
            p.setModuleId(model.getModuleId());
            MetaModule module = moduleMap.get(model.getModuleId());
            if (module != null) p.setModuleName(module.getModuleName());
        }
        return procs;
    }

    @Override
    public int syncLegacyProcs() {
        List<MetaModel> models = modelMapper.selectList(
                new QueryWrapper<MetaModel>().isNull("PROC_ID").eq("DATA_LAYER", "GBASE").eq("STATUS", 1));
        int synced = 0;
        for (MetaModel model : models) {
            if (!StringUtils.hasText(model.getTableName())) continue;
            String procName = TableNaming.processProcedure(model.getTableName());
            // 已登记过则只补关联，不重复登记
            MetaProc existing = getOne(new QueryWrapper<MetaProc>().eq("PROC_NAME", procName).last("LIMIT 1"));
            if (existing != null) {
                model.setProcId(existing.getId());
                modelMapper.updateById(model);
                continue;
            }
            String definition = readGbaseProcDefinition(procName);
            if (definition == null) continue;
            MetaProc proc = new MetaProc();
            proc.setProcCode(procName);
            proc.setProcName(procName);
            proc.setModelId(model.getId());
            proc.setDbType("GBASE");
            proc.setProcSql(normalizeProcSql(definition, procName));
            proc.setStatus(1);
            proc.setRemark("存量过程自动登记");
            saveProc(proc, false);
            synced++;
        }
        return synced;
    }

    /** 从 GBase 读取过程定义（SHOW CREATE PROCEDURE 第 3 列为 Create Procedure） */
    private String readGbaseProcDefinition(String procName) {
        if (!SAFE_IDENT.matcher(procName).matches()) return null;
        try {
            return gbaseJdbcTemplate.query("SHOW CREATE PROCEDURE " + procName, rs ->
                    rs.next() ? rs.getString(3) : null);
        } catch (Exception e) {
            log.warn("读取 GBase 过程定义失败 proc={}: {}", procName, e.getMessage());
            return null;
        }
    }

    /** GBase 导出的定义形如 CREATE DEFINER="dev"@"%" PROCEDURE "X"(...)，规范为可再次部署的 SQL */
    private String normalizeProcSql(String sql, String procName) {
        if (sql == null) return null;
        String result = sql.trim();
        result = result.replaceFirst("(?is)^\\s*CREATE\\s+DEFINER\\s*=\\s*\\S+\\s+PROCEDURE\\s+", "CREATE PROCEDURE ");
        result = result.replaceFirst("(?i)^CREATE\\s+PROCEDURE\\s+\"" + Pattern.quote(procName) + "\"", "CREATE PROCEDURE " + procName);
        return result;
    }

    @Override
    public void saveProc(MetaProc proc, boolean deploy) {
        if (!StringUtils.hasText(proc.getProcName()) || !SAFE_IDENT.matcher(proc.getProcName().trim()).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "存储过程名称不合法（仅字母开头，字母数字下划线）");
        }
        proc.setProcName(proc.getProcName().trim());
        if (!StringUtils.hasText(proc.getProcSql())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请录入完整的存储过程 SQL");
        }
        String declared = declaredName(proc.getProcSql());
        if (declared != null && !declared.equalsIgnoreCase(proc.getProcName())) {
            throw new BusinessException(ResultCode.PARAM_ERROR,
                    "SQL 中的存储过程名 " + declared + " 与填写的过程名 " + proc.getProcName() + " 不一致");
        }
        if (StringUtils.hasText(proc.getModelId()) && modelMapper.selectById(proc.getModelId()) == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "关联的报表模型不存在");
        }
        if (proc.getStatus() == null) proc.setStatus(1);
        if (!StringUtils.hasText(proc.getDbType())) proc.setDbType("GBASE");
        if (!StringUtils.hasText(proc.getProcCode())) proc.setProcCode(proc.getProcName());
        saveOrUpdate(proc);
        // 新过程由 MyBatis-Plus 回填 id 后再写回模型关联；先清掉旧关联避免一个模型残留多个过程
        modelMapper.update(new MetaModel(),
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<MetaModel>()
                        .eq("PROC_ID", proc.getId()).set("PROC_ID", null));
        if (StringUtils.hasText(proc.getModelId())) {
            MetaModel model = modelMapper.selectById(proc.getModelId());
            model.setProcId(proc.getId());
            modelMapper.updateById(model);
        }
        if (deploy) deployProc(proc.getProcName(), proc.getProcSql());
    }

    @Override
    public void removeProc(String id) {
        MetaProc proc = getById(id);
        if (proc == null) return;
        // 解除模型关联
        modelMapper.update(new MetaModel(),
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<MetaModel>()
                        .eq("PROC_ID", id).set("PROC_ID", null));
        removeById(id);
        try {
            gbaseJdbcTemplate.execute("DROP PROCEDURE IF EXISTS " + safeName(proc.getProcName()));
        } catch (Exception e) {
            log.warn("删除 GBase 存储过程失败 proc={}: {}", proc.getProcName(), e.getMessage());
        }
    }

    @Override
    public String resolveProcName(String modelId) {
        MetaModel model = modelMapper.selectById(modelId);
        if (model != null && StringUtils.hasText(model.getProcId())) {
            MetaProc proc = getById(model.getProcId());
            if (proc != null && Integer.valueOf(1).equals(proc.getStatus())
                    && StringUtils.hasText(proc.getProcName())) {
                return safeName(proc.getProcName());
            }
        }
        return model == null ? null : TableNaming.processProcedure(model.getTableName());
    }

    @Override
    public void deploy(String id) {
        MetaProc proc = getById(id);
        if (proc == null) throw new BusinessException(ResultCode.PARAM_ERROR, "过程定义不存在");
        deployProc(proc.getProcName(), proc.getProcSql());
    }

    private void deployProc(String name, String sql) {
        String safe = safeName(name);
        try {
            gbaseJdbcTemplate.execute("DROP PROCEDURE IF EXISTS " + safe);
            gbaseJdbcTemplate.execute(sql);
            log.info("GBase 存储过程部署成功 proc={}", safe);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "存储过程部署失败：" + (e.getMessage() == null ? e.toString() : e.getMessage()));
        }
    }

    private String declaredName(String sql) {
        Matcher m = PROC_DECL.matcher(sql);
        return m.find() ? m.group(1) : null;
    }

    private String safeName(String name) {
        if (!StringUtils.hasText(name) || !SAFE_IDENT.matcher(name.trim()).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "非法存储过程名: " + name);
        }
        return name.trim();
    }
}
