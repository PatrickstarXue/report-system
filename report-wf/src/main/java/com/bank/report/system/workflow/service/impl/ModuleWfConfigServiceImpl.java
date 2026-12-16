package com.bank.report.system.workflow.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.api.ResultCode;
import com.bank.report.system.workflow.dto.ModuleWfConfigSaveRequest;
import com.bank.report.system.workflow.entity.ModuleWfConfig;
import com.bank.report.system.workflow.entity.WfDefinition;
import com.bank.report.system.workflow.entity.WfNode;
import com.bank.report.system.workflow.entity.WfVersion;
import com.bank.report.system.workflow.mapper.ModuleWfConfigMapper;
import com.bank.report.system.workflow.mapper.WfNodeMapper;
import com.bank.report.system.workflow.mapper.WfVersionMapper;
import com.bank.report.system.workflow.service.ModuleWfConfigService;
import com.bank.report.system.workflow.service.WfDefinitionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 模块审批流程配置实现。
 * 每个模块在唯一流程 WF_DATA_REPORT 下拥有自己的版本快照：
 * 第 1 节点固定为经办节点（INITIATOR = 当前生成人），其后为模块自定义的审批节点。
 */
@Service
public class ModuleWfConfigServiceImpl implements ModuleWfConfigService {

    public static final String FLOW_CODE = "WF_DATA_REPORT";
    /** 经办节点编码沿用旧值，兼容待办页“删除”按钮与删除校验 */
    public static final String OPERATOR_NODE_CODE = "REPORT_GENERATION_TODO";

    @Autowired private ModuleWfConfigMapper configMapper;
    @Autowired private WfDefinitionService definitionService;
    @Autowired private WfVersionMapper versionMapper;
    @Autowired private WfNodeMapper nodeMapper;

    @Override
    public List<ModuleWfConfig> list(String moduleId) {
        if (!StringUtils.hasText(moduleId)) return Collections.emptyList();
        return configMapper.selectList(new QueryWrapper<ModuleWfConfig>()
                .eq("MODULE_ID", moduleId).eq("STATUS", 1).orderByAsc("SORT_NO"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(ModuleWfConfigSaveRequest request) {
        String moduleId = request.getModuleId();
        if (!StringUtils.hasText(moduleId)) throw new BusinessException(ResultCode.PARAM_ERROR, "模块ID不能为空");

        // 先创建一个新版本快照
        String versionId = publishSnapshot(moduleId, request.getNodes());

        // 删除旧配置并写入新配置（逻辑删除由 @TableLogic 处理）
        configMapper.delete(new QueryWrapper<ModuleWfConfig>().eq("MODULE_ID", moduleId));
        int sort = 2;
        if (request.getNodes() != null) {
            for (ModuleWfConfigSaveRequest.Node n : request.getNodes()) {
                ModuleWfConfig c = new ModuleWfConfig();
                c.setModuleId(moduleId);
                c.setVersionId(versionId);
                c.setNodeCode(StringUtils.hasText(n.getNodeCode()) ? n.getNodeCode() : "APPROVE" + sort);
                c.setNodeName(StringUtils.hasText(n.getNodeName()) ? n.getNodeName() : "审批" + (sort - 1));
                c.setSortNo(n.getSortNo() == null ? sort : n.getSortNo());
                c.setAssignType(StringUtils.hasText(n.getAssignType()) ? n.getAssignType() : "ROLE");
                c.setAssignValue(n.getAssignValue());
                c.setApproveMode(StringUtils.hasText(n.getApproveMode()) ? n.getApproveMode() : "ANY");
                c.setApproveRatio(n.getApproveRatio() == null ? 100 : n.getApproveRatio());
                c.setRejectAction(StringUtils.hasText(n.getRejectAction()) ? n.getRejectAction() : "BACK_TO_PREVIOUS");
                c.setTimeoutHours(n.getTimeoutHours() == null ? 0 : n.getTimeoutHours());
                c.setStatus(1);
                configMapper.insert(c);
                sort++;
            }
        }
    }

    @Override
    public String ensureVersion(String moduleId) {
        List<ModuleWfConfig> configs = list(moduleId);
        if (!configs.isEmpty() && StringUtils.hasText(configs.get(0).getVersionId())) {
            return configs.get(0).getVersionId();
        }
        // 兼容脚本初始化/旧数据：配置行存在但尚无快照版本时，按现有配置生成快照并回填 VERSION_ID
        List<ModuleWfConfigSaveRequest.Node> nodes = new ArrayList<>();
        for (ModuleWfConfig c : configs) {
            ModuleWfConfigSaveRequest.Node n = new ModuleWfConfigSaveRequest.Node();
            n.setNodeCode(c.getNodeCode());
            n.setNodeName(c.getNodeName());
            n.setAssignType(c.getAssignType());
            n.setAssignValue(c.getAssignValue());
            n.setApproveMode(c.getApproveMode());
            n.setApproveRatio(c.getApproveRatio());
            n.setRejectAction(c.getRejectAction());
            n.setTimeoutHours(c.getTimeoutHours());
            n.setSortNo(c.getSortNo());
            nodes.add(n);
        }
        String versionId = publishSnapshot(moduleId, nodes);
        for (ModuleWfConfig c : configs) {
            c.setVersionId(versionId);
            configMapper.updateById(c);
        }
        return versionId;
    }

    /** 创建版本快照：经办节点（INITIATOR） + 审批节点 */
    private String publishSnapshot(String moduleId, List<ModuleWfConfigSaveRequest.Node> approvalNodes) {
        WfDefinition def = definitionService.getByCode(FLOW_CODE);
        if (def == null || !"ENABLED".equals(def.getStatus())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "数据报送流程未初始化，请先执行 sql/14_data_report_flow_init_dm8.sql");
        }
        WfVersion version = new WfVersion();
        version.setDefId(def.getId());
        version.setVersionNo("M" + String.valueOf(moduleId.hashCode()).replace("-", "")
                + String.valueOf(System.currentTimeMillis()).substring(8));
        version.setStatus("HISTORY"); // 模块快照不抢占主版本，仅被实例引用
        version.setDescription("模块审批配置快照 module=" + moduleId);
        version.setPublishTime(LocalDateTime.now());
        version.setNodeCount(1 + (approvalNodes == null ? 0 : approvalNodes.size()));
        versionMapper.insert(version);

        // 经办节点：固定 INITIATOR，无需选人
        WfNode operator = new WfNode();
        operator.setVersionId(version.getId());
        operator.setNodeCode(OPERATOR_NODE_CODE);
        operator.setNodeName("经办确认");
        operator.setNodeType("APPROVE");
        operator.setAssignType("INITIATOR");
        operator.setAssignValue(null);
        operator.setApproveMode("ANY");
        operator.setApproveRatio(100);
        operator.setSortNo(1);
        operator.setRejectAction("BACK_TO_PREVIOUS");
        operator.setTimeoutHours(0);
        nodeMapper.insert(operator);

        int sort = 2;
        if (approvalNodes != null) {
            List<WfNode> created = new ArrayList<>();
            for (ModuleWfConfigSaveRequest.Node n : approvalNodes) {
                WfNode node = new WfNode();
                node.setVersionId(version.getId());
                node.setNodeCode(StringUtils.hasText(n.getNodeCode()) ? n.getNodeCode() : "APPROVE" + sort);
                node.setNodeName(StringUtils.hasText(n.getNodeName()) ? n.getNodeName() : "审批" + (sort - 1));
                node.setNodeType("APPROVE");
                node.setAssignType(StringUtils.hasText(n.getAssignType()) ? n.getAssignType() : "ROLE");
                node.setAssignValue(n.getAssignValue());
                node.setApproveMode(StringUtils.hasText(n.getApproveMode()) ? n.getApproveMode() : "ANY");
                node.setApproveRatio(n.getApproveRatio() == null ? 100 : n.getApproveRatio());
                node.setSortNo(n.getSortNo() == null ? sort : n.getSortNo());
                node.setRejectAction(StringUtils.hasText(n.getRejectAction()) ? n.getRejectAction() : "BACK_TO_PREVIOUS");
                node.setTimeoutHours(n.getTimeoutHours() == null ? 0 : n.getTimeoutHours());
                created.add(node);
                sort++;
            }
            for (WfNode node : created) nodeMapper.insert(node);
        }
        return version.getId();
    }
}
