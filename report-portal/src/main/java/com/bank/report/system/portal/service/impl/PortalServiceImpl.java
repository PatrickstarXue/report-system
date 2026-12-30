package com.bank.report.system.portal.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.common.api.auth.SysLookupApi;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.common.api.model.SysPermission;
import com.bank.report.common.api.model.SysRole;
import com.bank.report.common.api.model.SysRolePermission;
import com.bank.report.system.portal.dto.*;
import com.bank.report.system.portal.entity.ModuleFunc;
import com.bank.report.system.portal.entity.PortalFunc;
import com.bank.report.system.portal.mapper.ModuleFuncMapper;
import com.bank.report.system.portal.mapper.PortalFuncMapper;
import com.bank.report.system.mapper.SysPermissionMapper;
import com.bank.report.system.mapper.SysRoleMapper;
import com.bank.report.system.mapper.SysRolePermissionMapper;
import com.bank.report.system.metadata.service.impl.MetaLookupApiImpl;
import com.bank.report.system.service.impl.RolePermissionResolverImpl;
import com.bank.report.system.portal.service.PortalService;
import com.bank.report.system.report.dto.DataSaveRequest;
import com.bank.report.system.report.entity.ReportBatch;
import com.bank.report.system.report.mapper.ReportBatchMapper;
import com.bank.report.system.report.service.ReportDataService;
import com.bank.report.system.report.service.ReportLoadService;
import com.bank.report.system.report.util.ReportPeriod;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 门户总地图、动态菜单与模块工作区服务
 */
@Service
public class PortalServiceImpl extends ServiceImpl<PortalFuncMapper, PortalFunc> implements PortalService {

    private static final Set<String> SKIP_MENU_CODES = new HashSet<>(Arrays.asList(
            "menu:module:FIN_ASSET_LIAB", "menu:module:FCASH_DEPOSIT", "menu:module:CARD_OVERSEAS_TXN",
            "menu:module:FX_ACCOUNT", "menu:module:NONRESIDENT_TRANSFER", "menu:module:FX_SETTLEMENT_LARGE",
            "menu:module:SUSPECT_FX_VIOLATION", "menu:module:PERSONAL_BANK_ACCOUNT", "menu:module:TAX_ACCOUNT",
            "menu:function:COLLECT_REPORT", "menu:function:COLLECT_DATA", "menu:function:PROCESS_TODO",
            "menu:function:PROCESS_DONE",             "menu:function:PROCESS_REAPPLY", "menu:function:QUERY_REPORT",
            "menu:function:RECORD_COUNT_COMPARE", "menu:function:VALIDATE_RESULT", "menu:function:VALIDATE_RULE"
    ));

    private static final Set<String> SYSTEM_FIELD_CODES = new HashSet<>(Arrays.asList(
            "ID", "BATCH_ID", "DELETED", "CREATE_BY", "CREATE_TIME", "UPDATE_BY", "UPDATE_TIME", "OPERATOR_ID"
    ));

    private static final LinkedHashMap<String, String> CATEGORY_NAMES = new LinkedHashMap<>();
    static {
        CATEGORY_NAMES.put("NFRA", "国家金监局");
        CATEGORY_NAMES.put("PBOC", "中国人民银行");
        CATEGORY_NAMES.put("SAFE", "国家外汇管理局");
        CATEGORY_NAMES.put("SERVICE", "综合服务");
        CATEGORY_NAMES.put("SYSTEM", "系统管理");
    }
    private static final String DEFAULT_CATEGORY = "SAFE";

    /** 模块内功能分组：与模块工作区四类一致 */
    private static final LinkedHashMap<String, String> FUNC_CATEGORY_NAMES = new LinkedHashMap<>();
    static {
        FUNC_CATEGORY_NAMES.put("COLLECT", "数据采集");
        FUNC_CATEGORY_NAMES.put("PROCESS", "数据处理");
        FUNC_CATEGORY_NAMES.put("QUERY", "数据查询");
        FUNC_CATEGORY_NAMES.put("VALIDATE", "校验处理");
    }
    private static final Map<String, String> FUNC_CATEGORY_ICONS = new HashMap<>();
    static {
        FUNC_CATEGORY_ICONS.put("COLLECT", "document");
        FUNC_CATEGORY_ICONS.put("PROCESS", "bell");
        FUNC_CATEGORY_ICONS.put("QUERY", "search");
        FUNC_CATEGORY_ICONS.put("VALIDATE", "warning");
    }

    @Autowired private PortalFuncMapper portalFuncMapper;
    @Autowired private ModuleFuncMapper moduleFuncMapper;
    @Autowired private SysLookupApi sysLookupApi;
    @Autowired private SysPermissionMapper sysPermissionMapper;
    @Autowired private SysRolePermissionMapper sysRolePermissionMapper;
    @Autowired private SysRoleMapper sysRoleMapper;
    @Autowired private RolePermissionResolverImpl rolePermissionResolver;
    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private ReportBatchMapper reportBatchMapper;
    @Autowired private ReportDataService reportDataService;
    @Autowired private ReportLoadService reportLoadService;

    @Override
    public PortalMapVO map() {
        PortalMapVO vo = new PortalMapVO();
        List<MenuNode> roots = baseMenuTree(false);
        Map<String, List<MenuNode>> grouped = new LinkedHashMap<>();
        for (String category : CATEGORY_NAMES.keySet()) {
            grouped.put(category, new ArrayList<MenuNode>());
        }

        MenuNode systemRoot = firstChild(findByCode(roots, "system"));
        MenuNode scheduleRoot = firstChild(findByCode(roots, "menu:schedule"));
        MenuNode metaRoot = firstChild(findByCode(roots, "menu:meta"));
        addIfNotNull(grouped.get("SYSTEM"), moduleLink("system", "系统管理", firstPath(systemRoot, "/system/org"), "setting", anyAllowed(findByCode(roots, "system"))));
        addIfNotNull(grouped.get("SERVICE"), moduleLink("overview", "数据全景", "/portal/overview", "data-analysis", true));
        MenuNode aiRoot = aiCenterMenu();
        addIfNotNull(grouped.get("SERVICE"), moduleLink(aiRoot.getId(), aiRoot.getName(),
                aiRoot.getPath(), aiRoot.getIcon(), true));
        MenuNode messageRoot = messageCenterMenu();
        addIfNotNull(grouped.get("SERVICE"), moduleLink(messageRoot.getId(), messageRoot.getName(),
                messageRoot.getPath(), messageRoot.getIcon(), true));
        addIfNotNull(grouped.get("SYSTEM"), moduleLink("schedule", "数据调度", firstPath(scheduleRoot, "/schedule/job"), "data-line", anyAllowed(findByCode(roots, "menu:schedule"))));
        addIfNotNull(grouped.get("SYSTEM"), moduleLink("meta", "元数据配置", firstPath(metaRoot, "/meta/module"), "files", anyAllowed(findByCode(roots, "menu:meta"))));
        MenuNode monitorRoot = firstChild(findByCode(roots, "menu:monitor"));
        addIfNotNull(grouped.get("SYSTEM"), moduleLink("monitor", "监控预警", firstPath(monitorRoot, "/monitor/alert"), "warning", anyAllowed(findByCode(roots, "menu:monitor"))));

        List<MetaLookupApi.ModuleBrief> modules = metaLookupApi.enabledModules();
        for (MetaLookupApi.ModuleBrief module : modules) {
            String category = normalizeCategory(module.getRegulator());
            String path = "/module/home?moduleId=" + module.getId();
            MenuNode link = moduleLink(module.getId(), module.getModuleName(), path, "grid",
                    allowed("menu:module:" + module.getModuleCode()));
            link.setModuleId(module.getId());
            link.setModuleCode(module.getModuleCode());
            link.setCycleLabel(ReportPeriod.cycleLabel(module.getReportCycle()));
            grouped.computeIfAbsent(category, k -> new ArrayList<>()).add(link);
        }

        for (Map.Entry<String, String> entry : CATEGORY_NAMES.entrySet()) {
            MenuNode categoryNode = new MenuNode();
            categoryNode.setCode(entry.getKey());
            categoryNode.setName(entry.getValue());
            categoryNode.setChildren(grouped.getOrDefault(entry.getKey(), new ArrayList<MenuNode>()));
            categoryNode.setAllowed(!categoryNode.getChildren().isEmpty());
            vo.getCategories().add(categoryNode);
        }
        return vo;
    }

    @Override
    public List<MenuNode> myMenu() {
        List<MenuNode> roots = baseMenuTree(true);
        List<MenuNode> nodes = new ArrayList<>();
        List<MenuNode> systemChildren = new ArrayList<>(childrenOf(roots, "system"));
        addIfNotNull(nodes, moduleRoot(systemChildren, "system", "系统管理", "/system/org", "setting", "SYSTEM"));
        // 数据全景：合并「报送全景」与「数据字典」两个子菜单，与系统管理同级
        addIfNotNull(nodes, dataPanoramaMenu(systemChildren));
        // 智能协同：简报 + 校验归因 + 审批预审 + 知识问答 + 新规拆解
        addIfNotNull(nodes, aiCenterMenu());
        // 消息中心：全员默认可见，与系统管理同级，含三个子菜单
        addIfNotNull(nodes, messageCenterMenu());
        addIfNotNull(nodes, moduleRoot(childrenOf(roots, "menu:schedule"), "schedule", "数据调度", "/schedule/job", "data-line", "SYSTEM"));
        addIfNotNull(nodes, moduleRoot(childrenOf(roots, "menu:meta"), "meta", "元数据配置", "/meta/module", "files", "SYSTEM"));
        addIfNotNull(nodes, moduleRoot(childrenOf(roots, "menu:monitor"), "monitor", "监控预警", "/monitor/alert", "warning", "SYSTEM"));
        nodes.addAll(buildModuleMenuNodes());
        return nodes;
    }

    @Override
    public ModuleWorkbenchVO workbench(String moduleCode) {
        List<ModuleWorkbenchVO> modules = buildModules(true, true);
        return modules.stream()
                .filter(m -> Objects.equals(moduleCode, m.getModuleCode()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ResultCode.FORBIDDEN, "无权访问该模块或模块未启用"));
    }

    @Override
    public ModuleWorkbenchVO workbenchById(String moduleId) {
        List<ModuleWorkbenchVO> modules = buildModules(true, true);
        return modules.stream()
                .filter(m -> Objects.equals(moduleId, m.getModuleId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ResultCode.FORBIDDEN, "无权访问该模块或模块未启用"));
    }

    @Override
    public List<ModuleWorkbenchVO> moduleFunctions() {
        // 元数据配置的「配置菜单功能」需要列出全部启用功能（未绑定的 enabled=0），
        // 否则菜单一旦取消勾选就从列表里消失，页面上再也找不到、无法重新勾选回来。
        List<MetaLookupApi.ModuleBrief> modules = metaLookupApi.enabledModules();
        List<ModuleFunc> bindings = moduleFuncMapper.selectList(new QueryWrapper<ModuleFunc>().eq("DELETED", 0));
        Map<String, Set<String>> boundByModule = new HashMap<>();
        for (ModuleFunc binding : bindings) {
            if (Integer.valueOf(1).equals(binding.getEnabled())) {
                boundByModule.computeIfAbsent(binding.getModuleId(), k -> new HashSet<>()).add(binding.getFuncId());
            }
        }
        List<PortalFunc> funcs = portalFuncMapper.selectList(new QueryWrapper<PortalFunc>()
                .eq("STATUS", 1).eq("DELETED", 0).orderByAsc("SORT_NO"));

        List<ModuleWorkbenchVO> result = new ArrayList<>();
        for (MetaLookupApi.ModuleBrief module : modules) {
            ModuleWorkbenchVO vo = new ModuleWorkbenchVO();
            vo.setModuleId(module.getId());
            vo.setModuleCode(module.getModuleCode());
            vo.setModuleName(module.getModuleName());
            vo.setRegulator(module.getRegulator());
            vo.setReportCycle(module.getReportCycle());
            vo.setStatus(module.getStatus());
            Set<String> bound = boundByModule.getOrDefault(module.getId(), Collections.emptySet());
            for (PortalFunc func : funcs) {
                ModuleFunctionVO fvo = new ModuleFunctionVO();
                fvo.setFuncId(func.getId());
                fvo.setFuncCode(func.getFuncCode());
                fvo.setFuncName(func.getFuncName());
                fvo.setCategory(func.getCategory());
                fvo.setPath(func.getMenuPath());
                fvo.setIcon(func.getIcon());
                fvo.setEnabled(bound.contains(func.getId()) ? 1 : 0);
                fvo.setSortNo(func.getSortNo());
                vo.getFunctions().add(fvo);
            }
            result.add(vo);
        }
        result.sort(Comparator.comparing(ModuleWorkbenchVO::getModuleCode));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveModuleFunctions(ModuleFuncSaveRequest request) {
        MetaLookupApi.ModuleBrief module = metaLookupApi.module(request.getModuleId());
        if (module == null) {
            module = metaLookupApi.moduleByCode(request.getModuleId());
        }
        if (module == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "报送模块不存在");
        }

        List<String> funcIds = request.getFuncIds() == null ? Collections.emptyList() : request.getFuncIds();
        // 新配置中启用的功能
        Map<String, PortalFunc> wanted = new LinkedHashMap<>();
        for (String funcId : funcIds) {
            PortalFunc func = portalFuncMapper.selectById(funcId);
            if (func != null && Integer.valueOf(1).equals(func.getStatus())) {
                wanted.put(func.getId(), func);
            }
        }

        // 旧绑定：移除的菜单功能需级联删除 func 权限节点与角色授权
        List<ModuleFunc> oldBindings = moduleFuncMapper.selectList(
                new QueryWrapper<ModuleFunc>().eq("MODULE_ID", module.getId()));
        Set<String> removedFuncIds = new HashSet<>();
        for (ModuleFunc old : oldBindings) {
            if (!wanted.containsKey(old.getFuncId())) removedFuncIds.add(old.getFuncId());
        }
        moduleFuncMapper.hardDeleteByModuleId(module.getId());

        for (String funcId : removedFuncIds) {
            PortalFunc func = portalFuncMapper.selectById(funcId);
            if (func != null) removeFuncPermission(module.getModuleCode(), func);
        }

        // 模块权限节点作为 func 权限的父节点
        SysPermission modulePerm = sysPermissionMapper.selectOne(new QueryWrapper<SysPermission>()
                .eq("PERM_CODE", "menu:module:" + module.getModuleCode()).last("LIMIT 1"));
        String parentId = modulePerm == null ? null : modulePerm.getId();

        for (PortalFunc func : wanted.values()) {
            ModuleFunc binding = new ModuleFunc();
            binding.setModuleId(module.getId());
            binding.setFuncId(func.getId());
            binding.setEnabled(1);
            binding.setSortNo(func.getSortNo());
            moduleFuncMapper.insert(binding);
            ensureFuncPermission(parentId, module.getModuleCode(), func);
        }
        rolePermissionResolver.invalidateAll();
        MetaLookupApiImpl.invalidateAll();
    }

    /** 查询占用该菜单功能的角色名（删除前提示用） */
    @Override
    public List<String> moduleFuncUsage(String moduleId, String funcId) {
        MetaLookupApi.ModuleBrief module = metaLookupApi.module(moduleId);
        if (module == null) module = metaLookupApi.moduleByCode(moduleId);
        PortalFunc func = portalFuncMapper.selectById(funcId);
        if (module == null || func == null) return Collections.emptyList();
        String permCode = "func:" + module.getModuleCode() + ":" + func.getFuncCode();
        SysPermission perm = sysPermissionMapper.selectOne(new QueryWrapper<SysPermission>()
                .eq("PERM_CODE", permCode).last("LIMIT 1"));
        if (perm == null) return Collections.emptyList();
        List<SysRolePermission> grants = sysRolePermissionMapper.selectList(
                new QueryWrapper<SysRolePermission>().eq("PERMISSION_ID", perm.getId()));
        if (grants.isEmpty()) return Collections.emptyList();
        List<String> names = new ArrayList<>();
        for (SysRolePermission grant : grants) {
            SysRole role = sysRoleMapper.selectById(grant.getRoleId());
            if (role != null && !"1".equals(role.getId())) {
                names.add(role.getRoleName());
            }
        }
        return names;
    }

    private void ensureFuncPermission(String parentId, String moduleCode, PortalFunc func) {
        SysLookupApi.PermSpec spec = new SysLookupApi.PermSpec();
        spec.setParentId(parentId);
        spec.setPermCode("func:" + moduleCode + ":" + func.getFuncCode());
        spec.setPermName(func.getFuncName());
        spec.setPermType("BUTTON");
        spec.setSortNo(func.getSortNo());
        spec.setVisibleFlag(0);
        spec.setStatus(1);
        sysLookupApi.ensurePermission(spec);
    }

    private void removeFuncPermission(String moduleCode, PortalFunc func) {
        String permCode = "func:" + moduleCode + ":" + func.getFuncCode();
        SysPermission perm = sysPermissionMapper.selectOne(new QueryWrapper<SysPermission>()
                .eq("PERM_CODE", permCode).last("LIMIT 1"));
        if (perm == null) return;
        sysRolePermissionMapper.delete(new QueryWrapper<SysRolePermission>()
                .eq("PERMISSION_ID", perm.getId()));
        sysPermissionMapper.deleteById(perm.getId());
    }

    @Override
    public int generateInitialData(InitialDataGenerateRequest request) {
        ReportBatch batch = reportBatchMapper.selectById(request.getBatchId());
        if (batch == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "报送批次不存在");
        }
        if (!"DRAFT".equals(batch.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "仅草稿批次可生成初始数据");
        }

        String moduleId = StringUtils.hasText(request.getModuleId()) ? request.getModuleId() : batch.getModuleId();
        String modelId = request.getModelId();
        if (!StringUtils.hasText(modelId)) {
            MetaLookupApi.ModelBrief model = metaLookupApi.firstModelOfModule(moduleId);
            if (model == null) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "该模块尚未配置数据模型");
            }
            modelId = model.getId();
        }

        int rows = request.getRows() == null ? 10 : request.getRows();
        if (rows < 1 || rows > 1000) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "生成行数需在 1 到 1000 之间");
        }

        // GBase 业务库模型：先落 LOAD 跑批表，再调数据加工过程按数据日期产出 REPORT 表当期数据
        MetaLookupApi.ModelBrief targetModel = metaLookupApi.model(modelId);
        if (targetModel != null && "GBASE".equalsIgnoreCase(targetModel.getDataLayer())) {
            return reportLoadService.loadPeriod(batch.getId(), modelId, batch.getPeriod(), rows);
        }

        List<MetaLookupApi.FieldBrief> fields = metaLookupApi.fieldsOfModel(modelId);
        if (fields == null || fields.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "该数据模型尚未配置字段");
        }

        int generated = 0;
        for (int i = 1; i <= rows; i++) {
            Map<String, Object> data = new LinkedHashMap<>();
            for (MetaLookupApi.FieldBrief field : fields) {
                String code = field.getFieldCode();
                if (!StringUtils.hasText(code) || SYSTEM_FIELD_CODES.contains(code.toUpperCase())) {
                    continue;
                }
                Object value = initialValue(field, i);
                if (value != null) {
                    data.put(code, value);
                }
            }
            DataSaveRequest save = new DataSaveRequest();
            save.setBatchId(batch.getId());
            save.setModelId(modelId);
            save.setData(data);
            reportDataService.save(save);
            generated++;
        }
        return generated;
    }

    private Object initialValue(MetaLookupApi.FieldBrief field, int seq) {
        if (StringUtils.hasText(field.getDefaultValue())) {
            return field.getDefaultValue().replace("{seq}", String.valueOf(seq));
        }
        String type = field.getDataType() == null ? "VARCHAR" : field.getDataType().toUpperCase();
        if ("INTEGER".equals(type) || "BIGINT".equals(type) || "DECIMAL".equals(type)) {
            return seq;
        }
        if ("DATE".equals(type)) {
            return LocalDate.now().toString();
        }
        if ("TIMESTAMP".equals(type)) {
            return LocalDateTime.now().withNano(0).toString();
        }
        String value = "AUTO_" + field.getFieldCode() + "_" + seq;
        int len = field.getDataLength() == null || field.getDataLength() <= 0 ? 64 : field.getDataLength();
        return value.length() > len ? value.substring(0, len) : value;
    }

    private List<MenuNode> buildModuleMenuNodes() {
        Set<String> allowed = permissions();
        List<MenuNode> nodes = new ArrayList<>();
        for (ModuleWorkbenchVO module : buildModules(true, true)) {
            MenuNode node = new MenuNode();
            node.setId(module.getModuleId());
            node.setCode(module.getModuleCode());
            node.setName(module.getModuleName());
            node.setPath("/module/home?moduleId=" + module.getModuleId());
            node.setIcon("grid");
            node.setSortNo(nodes.size() + 1);
            node.setModuleId(module.getModuleId());
            node.setModuleCode(module.getModuleCode());
            node.setCategory(normalizeCategory(module.getRegulator()));
            node.setAllowed(Boolean.TRUE);
            // 模块内功能按 数据采集/数据处理/数据查询/校验处理 四类建父级菜单
            Map<String, MenuNode> groups = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : FUNC_CATEGORY_NAMES.entrySet()) {
                MenuNode group = new MenuNode();
                group.setId("group-" + entry.getKey() + "-" + module.getModuleId());
                group.setCode("group-" + entry.getKey());
                group.setName(entry.getValue());
                group.setIcon(FUNC_CATEGORY_ICONS.get(entry.getKey()));
                group.setSortNo(new java.util.ArrayList<>(FUNC_CATEGORY_NAMES.keySet()).indexOf(entry.getKey()) + 1);
                group.setModuleId(module.getModuleId());
                group.setModuleCode(module.getModuleCode());
                groups.put(entry.getKey(), group);
            }
            for (ModuleFunctionVO func : module.getFunctions()) {
                if (!allowedModuleFunc(module.getModuleCode(), func.getFuncCode())) {
                    continue;
                }
                MenuNode child = new MenuNode();
                child.setId(func.getFuncId());
                child.setCode(func.getFuncCode());
                child.setName(func.getFuncName());
                child.setPath(replacePath(func.getPath(), module.getModuleId(), module.getModuleCode()));
                child.setIcon(func.getIcon());
                child.setSortNo(func.getSortNo());
                child.setModuleId(module.getModuleId());
                child.setModuleCode(module.getModuleCode());
                MenuNode group = groups.get(func.getCategory());
                if (group == null) group = groups.get("PROCESS");
                group.getChildren().add(child);
            }
            for (MenuNode group : groups.values()) {
                if (!group.getChildren().isEmpty()) {
                    group.getChildren().sort(Comparator.comparing(MenuNode::getSortNo, Comparator.nullsLast(Integer::compareTo)));
                    node.getChildren().add(group);
                }
            }
            nodes.add(node);
        }
        return nodes;
    }

    private List<ModuleWorkbenchVO> buildModules(boolean permissionFilter, boolean enabledOnly) {
        List<MetaLookupApi.ModuleBrief> modules = metaLookupApi.enabledModules();
        List<ModuleFunc> bindings = moduleFuncMapper.selectList(new QueryWrapper<ModuleFunc>().eq("DELETED", 0));
        List<PortalFunc> funcs = portalFuncMapper.selectList(new QueryWrapper<PortalFunc>()
                .eq("STATUS", 1).eq("DELETED", 0).orderByAsc("SORT_NO"));
        Map<String, PortalFunc> funcMap = funcs.stream().collect(Collectors.toMap(PortalFunc::getId, f -> f));

        List<ModuleWorkbenchVO> result = new ArrayList<>();
        for (MetaLookupApi.ModuleBrief module : modules) {
            if (permissionFilter && !allowed("menu:module:" + module.getModuleCode())) {
                continue;
            }
            ModuleWorkbenchVO vo = new ModuleWorkbenchVO();
            vo.setModuleId(module.getId());
            vo.setModuleCode(module.getModuleCode());
            vo.setModuleName(module.getModuleName());
            vo.setRegulator(module.getRegulator());
            vo.setReportCycle(module.getReportCycle());
            vo.setStatus(module.getStatus());

            List<ModuleFunc> moduleBindings = bindings.stream()
                    .filter(b -> Objects.equals(module.getId(), b.getModuleId()))
                    .collect(Collectors.toList());
            if (moduleBindings.isEmpty()) {
                continue;
            }
            for (ModuleFunc binding : moduleBindings) {
                if (enabledOnly && !Integer.valueOf(1).equals(binding.getEnabled())) {
                    continue;
                }
                PortalFunc func = funcMap.get(binding.getFuncId());
                if (func == null) {
                    continue;
                }
                if (permissionFilter && !allowedModuleFunc(module.getModuleCode(), func.getFuncCode())) {
                    continue;
                }
                ModuleFunctionVO fvo = new ModuleFunctionVO();
                fvo.setFuncId(func.getId());
                fvo.setFuncCode(func.getFuncCode());
                fvo.setFuncName(func.getFuncName());
                fvo.setCategory(func.getCategory());
                fvo.setPath(func.getMenuPath());
                fvo.setIcon(func.getIcon());
                fvo.setEnabled(binding.getEnabled());
                fvo.setSortNo(func.getSortNo());
                vo.getFunctions().add(fvo);
            }
            if (!vo.getFunctions().isEmpty()) {
                vo.getFunctions().sort(Comparator.comparing(ModuleFunctionVO::getSortNo,
                        Comparator.nullsLast(Integer::compareTo)));
                result.add(vo);
            }
        }
        result.sort(Comparator.comparing(ModuleWorkbenchVO::getModuleCode));
        return result;
    }

    private List<MenuNode> baseMenuTree(boolean permissionFilter) {
        // 菜单节点由系统管理服务提供：拆服务后这里是 Feign 调用，
        // 排除规则（SKIP_MENU_CODES）在服务端过滤，避免取回全量再筛。
        List<SysLookupApi.PermBrief> permissions = sysLookupApi.visiblePermissions(new ArrayList<>(SKIP_MENU_CODES));
        Map<String, List<SysLookupApi.PermBrief>> childrenMap = new HashMap<>();
        for (SysLookupApi.PermBrief p : permissions) {
            childrenMap.computeIfAbsent(p.getParentId() == null ? "0" : p.getParentId(), k -> new ArrayList<>()).add(p);
        }
        List<MenuNode> roots = new ArrayList<>();
        for (SysLookupApi.PermBrief p : childrenMap.getOrDefault("0", Collections.emptyList())) {
            MenuNode node = toMenuNode(p, childrenMap, permissionFilter);
            if (node != null) {
                roots.add(node);
            }
        }
        roots.sort(Comparator.comparing(MenuNode::getSortNo, Comparator.nullsLast(Integer::compareTo)));
        return roots;
    }

    private MenuNode toMenuNode(SysLookupApi.PermBrief permission, Map<String, List<SysLookupApi.PermBrief>> childrenMap, boolean permissionFilter) {
        boolean selfAllowed = !permissionFilter || allowed(permission.getPermCode());
        List<MenuNode> children = new ArrayList<>();
        for (SysLookupApi.PermBrief child : childrenMap.getOrDefault(permission.getId(), Collections.emptyList())) {
            MenuNode node = toMenuNode(child, childrenMap, permissionFilter);
            if (node != null) {
                children.add(node);
            }
        }
        if (!selfAllowed && children.isEmpty()) {
            return null;
        }
        if (!"MENU".equals(permission.getPermType()) && !children.isEmpty()) {
            return children.get(0);
        }
        MenuNode node = new MenuNode();
        node.setId(permission.getId());
        node.setCode(permission.getPermCode());
        node.setName(permission.getPermName());
        node.setType(permission.getPermType());
        node.setPath(permission.getMenuPath());
        node.setIcon(permission.getIcon());
        node.setSortNo(permission.getSortNo());
        node.setAllowed(allowed(permission.getPermCode()));
        node.setChildren(children);
        children.sort(Comparator.comparing(MenuNode::getSortNo, Comparator.nullsLast(Integer::compareTo)));
        return node;
    }

    private String normalizeCategory(String regulator) {
        if (!StringUtils.hasText(regulator)) {
            return DEFAULT_CATEGORY;
        }
        String value = regulator.trim().toUpperCase(Locale.ROOT);
        if (CATEGORY_NAMES.containsKey(value)) {
            return value;
        }
        if ("国家金监局".equals(regulator)) {
            return "NFRA";
        }
        if ("中国人民银行".equals(regulator)) {
            return "PBOC";
        }
        if ("国家外汇管理局".equals(regulator)) {
            return "SAFE";
        }
        if ("系统管理".equals(regulator)) {
            return "SYSTEM";
        }
        return DEFAULT_CATEGORY;
    }

    private MenuNode moduleLink(String id, String name, String path, String icon, boolean allowed) {
        MenuNode node = new MenuNode();
        node.setId(id);
        node.setName(name);
        node.setPath(path);
        node.setIcon(icon);
        node.setAllowed(allowed);
        return node;
    }

    /** 消息中心菜单（全员默认可见，无需表级/功能点授权） */
    private MenuNode messageCenterMenu() {
        MenuNode root = new MenuNode();
        root.setId("menu-message-center");
        root.setCode("MENU_MESSAGE_CENTER");
        root.setName("消息中心");
        root.setPath("/message?type=SITE");
        root.setIcon("bell");
        root.setSortNo(900);
        String[][] subs = {
                {"SITE", "站内消息", "/message?type=SITE"},
                {"APP", "应用消息", "/message?type=APP"},
                {"EXTERNAL", "外部消息", "/message?type=EXTERNAL"}
        };
        for (int i = 0; i < subs.length; i++) {
            MenuNode sub = new MenuNode();
            sub.setId("menu-message-" + subs[i][0].toLowerCase());
            sub.setCode("MENU_MESSAGE_" + subs[i][0]);
            sub.setName(subs[i][1]);
            sub.setPath(subs[i][2]);
            sub.setIcon("bell");
            sub.setSortNo(i + 1);
            root.getChildren().add(sub);
        }
        return root;
    }

    /** 智能协同菜单：简报 + 四个业务场景，全员可见 */
    private MenuNode aiCenterMenu() {
        MenuNode root = new MenuNode();
        root.setId("ai");
        root.setCode("MENU_AI_CENTER");
        root.setName("智能协同");
        root.setPath("/ai/center");
        root.setIcon("magic-stick");
        root.setSortNo(890);
        String[][] subs = {
                {"brief", "报送简报", "/ai/center?scene=brief"},
                {"validation", "校验失败归因", "/ai/center?scene=validation"},
                {"review", "审批预审", "/ai/center?scene=review"},
                {"qa", "知识问答", "/ai/center?scene=qa"},
                {"change", "新规变更拆解", "/ai/center?scene=change"}
        };
        for (int i = 0; i < subs.length; i++) {
            MenuNode sub = new MenuNode();
            sub.setId("ai-" + subs[i][0]);
            sub.setCode("MENU_AI_" + subs[i][0].toUpperCase());
            sub.setName(subs[i][1]);
            sub.setPath(subs[i][2]);
            sub.setIcon("magic-stick");
            sub.setSortNo(i + 1);
            root.getChildren().add(sub);
        }
        return root;
    }

    /** 数据全景：合并「报送全景」与「数据字典」两个子菜单（数据字典从系统管理摘出，沿用原权限控制） */
    private MenuNode dataPanoramaMenu(List<MenuNode> systemChildren) {
        MenuNode root = moduleLink("overview", "数据全景", "/portal/overview", "data-analysis", true);
        root.setSortNo(880);
        root.setCategory("SYSTEM");

        MenuNode overview = moduleLink("overview-report", "报送全景", "/portal/overview", "data-analysis", true);
        overview.setSortNo(1);
        root.getChildren().add(overview);

        Iterator<MenuNode> it = systemChildren.iterator();
        while (it.hasNext()) {
            MenuNode child = it.next();
            if ("menu:system:dict".equals(child.getCode())) {
                it.remove();
                child.setSortNo(2);
                root.getChildren().add(child);
                break;
            }
        }
        return root;
    }

    private MenuNode moduleRoot(List<MenuNode> children, String id, String name, String fallbackPath, String icon, String category) {
        if (children == null || children.isEmpty()) {
            return null;
        }
        MenuNode node = moduleLink(id, name, firstPath(children.get(0), fallbackPath), icon, true);
        node.setCategory(category);
        node.setChildren(children);
        return node;
    }

    private MenuNode firstChild(MenuNode node) {
        if (node == null || node.getChildren().isEmpty()) {
            return null;
        }
        return node.getChildren().get(0);
    }

    private String firstPath(MenuNode node, String fallback) {
        if (node == null) {
            return fallback;
        }
        if (StringUtils.hasText(node.getPath())) {
            return node.getPath();
        }
        return node.getChildren().isEmpty() ? fallback : firstPath(node.getChildren().get(0), fallback);
    }

    private boolean anyAllowed(MenuNode node) {
        if (node == null) {
            return false;
        }
        if (nodeAllowed(node)) {
            return true;
        }
        for (MenuNode child : node.getChildren()) {
            if (anyAllowed(child)) {
                return true;
            }
        }
        return false;
    }

    private boolean nodeAllowed(MenuNode node) {
        return node != null && !Boolean.FALSE.equals(node.getAllowed());
    }

    private String defaultString(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }

    private void addIfNotNull(List<MenuNode> nodes, MenuNode node) {
        if (node != null) {
            nodes.add(node);
        }
    }

    private List<MenuNode> childrenOf(List<MenuNode> roots, String code) {
        MenuNode node = findByCode(roots, code);
        return node == null ? Collections.emptyList() : node.getChildren();
    }

    private MenuNode findByCode(List<MenuNode> nodes, String code) {
        for (MenuNode node : nodes) {
            if (Objects.equals(code, node.getCode())) {
                return node;
            }
            MenuNode found = findByCode(node.getChildren(), code);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private String replacePath(String path, String moduleId, String moduleCode) {
        if (path == null) {
            return "/portal";
        }
        return path.replace("{moduleId}", moduleId).replace("{moduleCode}", moduleCode);
    }

    private Set<String> permissions() {
        LoginUser user = UserContext.require();
        return user.getPermissions() == null ? Collections.emptySet() : user.getPermissions();
    }

    private boolean allowed(String code) {
        LoginUser user = UserContext.require();
        return user.isSuperAdmin() || permissions().contains(code);
    }

    /**
     * 模块级功能权限判定：优先新码 func:<模块CODE>:<功能CODE>；
     * 仅当角色完全没有任何模块级 func 权限（尚未迁移的历史角色）时，
     * 才回退到旧的全局 menu:function:<功能CODE>，避免旧全局权限跨模块放行、
     * 破坏"只授权部分功能"的精细授权结果。
     */
    private boolean allowedModuleFunc(String moduleCode, String funcCode) {
        LoginUser user = UserContext.require();
        if (user.isSuperAdmin()) {
            return true;
        }
        Set<String> perms = permissions();
        if (perms.contains("func:" + moduleCode + ":" + funcCode)) {
            return true;
        }
        boolean migrated = perms.stream().anyMatch(p -> p != null && p.startsWith("func:"));
        return !migrated && perms.contains("menu:function:" + funcCode);
    }
}
