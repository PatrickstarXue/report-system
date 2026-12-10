package com.bank.report.system.report.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.report.dto.BatchCreateRequest;
import com.bank.report.system.report.dto.BatchQuery;
import com.bank.report.system.report.dto.TransitionRequest;
import com.bank.report.system.report.entity.ReportBatch;
import com.bank.report.system.report.entity.ReportStatus;
import com.bank.report.system.report.gateway.ApprovalGateway;
import com.bank.report.system.report.gateway.NotificationGateway;
import com.bank.report.system.report.gateway.ValidationGateway;
import com.bank.report.system.report.mapper.ReportBatchMapper;
import com.bank.report.system.report.mapper.ReportStatusMapper;
import com.bank.report.system.report.service.ReportBatchService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static com.bank.report.system.report.service.ReportBatchService.*;

@Service
public class ReportBatchServiceImpl extends ServiceImpl<ReportBatchMapper, ReportBatch> implements ReportBatchService {

    @Autowired private ReportStatusMapper statusMapper;
    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private ValidationGateway validationGateway;
    @Autowired private ApprovalGateway approvalGateway;
    @Autowired private NotificationGateway notificationGateway;

    @Override
    public String create(BatchCreateRequest request) {
        LoginUser user = currentUser();
        MetaLookupApi.ModuleBrief metaModule = metaLookupApi.module(request.getModuleId());
        String moduleCode = metaModule == null ? request.getModuleId() : metaModule.getModuleCode();

        ReportBatch batch = new ReportBatch();
        batch.setBatchNo(moduleCode + "-" + request.getPeriod() + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        batch.setModuleId(request.getModuleId());
        batch.setModuleCode(moduleCode);
        batch.setPeriod(request.getPeriod());
        batch.setStatus(STATUS_DRAFT);
        batch.setTotalCount(0);
        batch.setErrorCount(0);
        batch.setWarningCount(0);
        batch.setOperatorId(user.getUserId());
        batch.setOperatorName(user.getRealName());
        batch.setOrgId(user.getOrgId());
        batch.setOrgCode(user.getOrgCode());
        batch.setRemark(request.getRemark());
        save(batch);

        writeStatus(batch.getId(), null, STATUS_DRAFT, "创建批次");
        notificationGateway.notify(batch.getId(), "CREATED", "批次创建成功");
        return batch.getId();
    }

    @Override
    public PageResult<ReportBatch> page(BatchQuery query) {
        QueryWrapper<ReportBatch> w = new QueryWrapper<>();
        if (query.getModuleId() != null && !query.getModuleId().isEmpty()) w.eq("MODULE_ID", query.getModuleId());
        if (query.getPeriod() != null && !query.getPeriod().isEmpty()) w.eq("PERIOD", query.getPeriod());
        if (query.getStatus() != null && !query.getStatus().isEmpty()) w.eq("STATUS", query.getStatus());
        w.orderByDesc("CREATE_TIME");
        IPage<ReportBatch> p = page(new Page<>(query.getPageNum(), query.getPageSize()), w);
        return PageResult.of(p);
    }

    @Override
    public void transition(TransitionRequest request) {
        ReportBatch batch = getById(request.getBatchId());
        if (batch == null) throw new BusinessException(ResultCode.PARAM_ERROR, "批次不存在");
        String from = batch.getStatus();
        String to = request.getToStatus();
        if (!canTransition(from, to)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不允许从 " + from + " 流转到 " + to);
        }
        LoginUser user = currentUser();

        // 提交前执行校验网关
        if (STATUS_SUBMITTED.equals(to)) {
            List<ValidationGateway.ValidationIssue> issues = validationGateway.validate(batch.getId(), null);
            if (issues != null && !issues.isEmpty()) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "校验未通过：" + issues.get(0).getMessage());
            }
            batch.setSubmitTime(LocalDateTime.now());
            String flowId = approvalGateway.start(batch.getId(), user.getUserId(), user.getRealName());
            if (flowId != null) {
                batch.setRemark((batch.getRemark() == null ? "" : batch.getRemark() + " ") + "[审批实例:" + flowId + "]");
            }
        }
        if (STATUS_APPROVED.equals(to)) batch.setApproveTime(LocalDateTime.now());
        if (STATUS_REPORTED.equals(to)) batch.setReportTime(LocalDateTime.now());

        batch.setStatus(to);
        updateById(batch);
        writeStatus(batch.getId(), from, to, request.getOpinion());
        notificationGateway.notify(batch.getId(), to, request.getOpinion());
    }

    @Override
    public List<ReportStatus> statusFlow(String batchId) {
        return statusMapper.selectList(new QueryWrapper<ReportStatus>().eq("BATCH_ID", batchId).orderByAsc("CREATE_TIME"));
    }

    private void writeStatus(String batchId, String from, String to, String opinion) {
        LoginUser user = currentUserSafe();
        ReportStatus rs = new ReportStatus();
        rs.setBatchId(batchId);
        rs.setFromStatus(from);
        rs.setToStatus(to);
        rs.setOperatorId(user == null ? null : user.getUserId());
        rs.setOperatorName(user == null ? null : user.getRealName());
        rs.setOpinion(opinion);
        rs.setCreateTime(LocalDateTime.now());
        statusMapper.insert(rs);
    }

    private boolean canTransition(String from, String to) {
        if (STATUS_DRAFT.equals(from)) return STATUS_SUBMITTED.equals(to);
        if (STATUS_SUBMITTED.equals(from)) return STATUS_APPROVED.equals(to) || STATUS_REJECTED.equals(to) || STATUS_DRAFT.equals(to);
        if (STATUS_REJECTED.equals(from)) return STATUS_DRAFT.equals(to);
        if (STATUS_APPROVED.equals(from)) return STATUS_REPORTED.equals(to) || STATUS_DRAFT.equals(to);
        if (STATUS_REPORTED.equals(from)) return STATUS_ERROR.equals(to) || STATUS_DRAFT.equals(to);
        if (STATUS_ERROR.equals(from)) return STATUS_DRAFT.equals(to);
        return false;
    }

    private LoginUser currentUser() {
        LoginUser user = UserContext.get();
        if (user == null) throw new BusinessException(ResultCode.UNAUTHORIZED);
        return user;
    }

    private LoginUser currentUserSafe() {
        return UserContext.get();
    }
}
