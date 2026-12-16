package com.bank.report.system.workflow.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.api.ResultCode;
import com.bank.report.system.workflow.dto.DefinitionQuery;
import com.bank.report.system.workflow.dto.DefinitionSaveRequest;
import com.bank.report.system.workflow.dto.NodeSaveRequest;
import com.bank.report.system.workflow.entity.*;
import com.bank.report.system.workflow.mapper.WfDefinitionMapper;
import com.bank.report.system.workflow.mapper.WfNodeMapper;
import com.bank.report.system.workflow.mapper.WfVersionMapper;
import com.bank.report.system.workflow.service.WfDefinitionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class WfDefinitionServiceImpl extends ServiceImpl<WfDefinitionMapper, WfDefinition> implements WfDefinitionService {

    @Autowired private WfVersionMapper versionMapper;
    @Autowired private WfNodeMapper nodeMapper;

    @Override
    public PageResult<WfDefinition> page(DefinitionQuery query) {
        QueryWrapper<WfDefinition> w = new QueryWrapper<>();
        if (StringUtils.hasText(query.getDefCode())) w.like("DEF_CODE", query.getDefCode());
        if (StringUtils.hasText(query.getDefName())) w.like("DEF_NAME", query.getDefName());
        if (StringUtils.hasText(query.getStatus())) w.eq("STATUS", query.getStatus());
        w.orderByAsc("DEF_CODE");
        IPage<WfDefinition> p = page(new Page<>(query.getPageNum(), query.getPageSize()), w);
        return PageResult.of(p);
    }

    @Override
    public String create(DefinitionSaveRequest request) {
        if (getByCode(request.getDefCode()) != null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "流程编码已存在");
        }
        WfDefinition def = new WfDefinition();
        def.setDefCode(request.getDefCode());
        def.setDefName(request.getDefName());
        def.setBizType(StringUtils.hasText(request.getBizType()) ? request.getBizType() : "REPORT_BATCH");
        def.setStatus(StringUtils.hasText(request.getStatus()) ? request.getStatus() : "ENABLED");
        def.setDescription(request.getDescription());
        save(def);
        publishVersion(def, "V1", request.getNodes());
        return def.getId();
    }

    @Override
    public void update(DefinitionSaveRequest request) {
        WfDefinition def = getById(request.getId());
        if (def == null) throw new BusinessException(ResultCode.PARAM_ERROR, "流程定义不存在");
        def.setDefName(request.getDefName());
        def.setBizType(request.getBizType());
        def.setDescription(request.getDescription());
        updateById(def);
        // 节点配置变更走新版本，保护在途实例
        if (request.getNodes() != null && !request.getNodes().isEmpty()) {
            publishVersion(def, nextVersionNo(def.getId()), request.getNodes());
        }
    }

    @Override
    public String publish(String defId, String description) {
        WfDefinition def = getById(defId);
        if (def == null) throw new BusinessException(ResultCode.PARAM_ERROR, "流程定义不存在");
        List<WfNode> oldNodes = nodes(defId);
        List<NodeSaveRequest> reqNodes = oldNodes.stream().map(n -> {
            NodeSaveRequest r = new NodeSaveRequest();
            r.setNodeCode(n.getNodeCode());
            r.setNodeName(n.getNodeName());
            r.setNodeType(n.getNodeType());
            r.setAssignType(n.getAssignType());
            r.setAssignValue(n.getAssignValue());
            r.setApproveMode(n.getApproveMode());
            r.setApproveRatio(n.getApproveRatio());
            r.setSortNo(n.getSortNo());
            r.setRejectAction(n.getRejectAction());
            r.setRejectNodeCode(n.getRejectNodeCode());
            r.setTimeoutHours(n.getTimeoutHours());
            r.setRemark(description);
            return r;
        }).collect(Collectors.toList());
        if (reqNodes.isEmpty()) throw new BusinessException(ResultCode.PARAM_ERROR, "流程尚未配置节点");
        return publishVersion(def, nextVersionNo(defId), reqNodes);
    }

    @Override
    public void toggle(String defId, String status) {
        WfDefinition def = getById(defId);
        if (def == null) throw new BusinessException(ResultCode.PARAM_ERROR, "流程定义不存在");
        def.setStatus(status);
        updateById(def);
    }

    @Override
    public List<WfNode> nodes(String defId) {
        WfDefinition def = getById(defId);
        if (def == null || !StringUtils.hasText(def.getCurrentVersion())) return Collections.emptyList();
        return nodeMapper.selectList(new QueryWrapper<WfNode>()
                .eq("VERSION_ID", def.getCurrentVersion())
                .orderByAsc("SORT_NO"));
    }

    @Override
    public List<WfVersion> versions(String defId) {
        return versionMapper.selectList(new QueryWrapper<WfVersion>()
                .eq("DEF_ID", defId).orderByDesc("CREATE_TIME"));
    }

    @Override
    public WfDefinition getByCode(String defCode) {
        return getOne(new QueryWrapper<WfDefinition>().eq("DEF_CODE", defCode));
    }

    private String nextVersionNo(String defId) {
        Long count = versionMapper.selectCount(new QueryWrapper<WfVersion>().eq("DEF_ID", defId));
        return "V" + ((count == null ? 0 : count) + 1);
    }

    private String publishVersion(WfDefinition def, String versionNo, List<NodeSaveRequest> nodes) {
        WfVersion version = new WfVersion();
        version.setDefId(def.getId());
        version.setVersionNo(versionNo);
        version.setNodeCount(nodes == null ? 0 : nodes.size());
        version.setStatus("ACTIVE");
        version.setPublishTime(LocalDateTime.now());
        versionMapper.insert(version);

        // 旧版本归档，在途实例仍持有 version_id 不受影响
        if (StringUtils.hasText(def.getCurrentVersion())) {
            WfVersion old = versionMapper.selectById(def.getCurrentVersion());
            if (old != null) {
                old.setStatus("HISTORY");
                versionMapper.updateById(old);
            }
        }

        if (nodes != null) {
            int sort = 1;
            for (NodeSaveRequest r : nodes) {
                WfNode node = new WfNode();
                node.setVersionId(version.getId());
                node.setNodeCode(r.getNodeCode());
                node.setNodeName(r.getNodeName());
                node.setNodeType(StringUtils.hasText(r.getNodeType()) ? r.getNodeType() : "APPROVE");
                node.setAssignType(StringUtils.hasText(r.getAssignType()) ? r.getAssignType() : "ROLE");
                node.setAssignValue(r.getAssignValue());
                node.setApproveMode(StringUtils.hasText(r.getApproveMode()) ? r.getApproveMode() : "ANY");
                node.setApproveRatio(r.getApproveRatio() == null ? 100 : r.getApproveRatio());
                node.setSortNo(r.getSortNo() == null ? sort : r.getSortNo());
                node.setRejectAction(StringUtils.hasText(r.getRejectAction()) ? r.getRejectAction() : "BACK_TO_PREVIOUS");
                node.setRejectNodeCode(r.getRejectNodeCode());
                node.setTimeoutHours(r.getTimeoutHours() == null ? 0 : r.getTimeoutHours());
                node.setRemark(r.getRemark());
                nodeMapper.insert(node);
                sort++;
            }
        }

        def.setCurrentVersion(version.getId());
        updateById(def);
        return version.getId();
    }
}
