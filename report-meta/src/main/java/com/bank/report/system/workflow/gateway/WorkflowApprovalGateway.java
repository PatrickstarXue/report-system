package com.bank.report.system.workflow.gateway;

import com.bank.report.system.report.entity.ReportBatch;
import com.bank.report.system.report.gateway.ApprovalGateway;
import com.bank.report.system.report.mapper.ReportBatchMapper;
import com.bank.report.system.workflow.entity.WfInstance;
import com.bank.report.system.workflow.service.ModuleWfConfigService;
import com.bank.report.system.workflow.service.WfInstanceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 真实审批网关：批次提交时发起系统唯一的数据报送流程（按模块自定义审批节点）
 */
@Component
public class WorkflowApprovalGateway implements ApprovalGateway {

    /** 系统唯一流程：数据报送流程 */
    public static final String DEFAULT_FLOW_CODE = "WF_DATA_REPORT";

    @Autowired private WfInstanceService instanceService;
    @Autowired private ReportBatchMapper batchMapper;
    @Autowired private ModuleWfConfigService moduleWfConfigService;

    @Override
    public String start(String batchId, String operatorId, String operatorName) {
        ReportBatch batch = batchMapper.selectById(batchId);
        String title = batch == null ? "数据报送审批" : "数据报送审批-" + batch.getBatchNo();
        String versionId = batch == null ? null : moduleWfConfigService.ensureVersion(batch.getModuleId());
        return instanceService.startWithVersion(DEFAULT_FLOW_CODE, versionId, batchId, "REPORT_BATCH",
                title, operatorId, operatorName);
    }

    @Override
    public boolean isApproved(String batchId) {
        WfInstance inst = instanceService.currentByBiz(batchId);
        return inst != null && "APPROVED".equals(inst.getStatus());
    }
}
