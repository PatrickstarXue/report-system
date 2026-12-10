package com.bank.report.system.workflow.listener;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.system.report.dto.TransitionRequest;
import com.bank.report.system.report.entity.SysReportGeneration;
import com.bank.report.system.report.mapper.SysReportGenerationMapper;
import com.bank.report.system.report.service.ReportBatchService;
import com.bank.report.system.workflow.event.WorkflowCompletedEvent;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 流程终审后同步业务批次状态；审批引擎不直接依赖报送模块核心代码
 */
@Component
public class WorkflowStatusListener {

    @Autowired private ReportBatchService batchService;
    @Autowired private SysReportGenerationMapper generationMapper;

    @EventListener
    public void onCompleted(WorkflowCompletedEvent event) {
        if ("REPORT_GENERATION".equals(event.getBizType())) {
            onDataReportCompleted(event);
            return;
        }
        if (!"REPORT_BATCH".equals(event.getBizType())) return;
        if (!"APPROVED".equals(event.getResult()) && !"REJECTED".equals(event.getResult())) return;
        TransitionRequest request = new TransitionRequest();
        request.setBatchId(event.getBizId());
        request.setToStatus(event.getResult());
        request.setOpinion("审批" + ("APPROVED".equals(event.getResult()) ? "通过" : "驳回") + "：" + event.getOpinion());
        try {
            batchService.transition(request);
        } catch (Exception e) {
            // 业务状态可能已由人工流转，避免审批请求整体失败
            System.err.println("[workflow] sync batch status failed: " + e.getMessage());
        }
    }

    /** 数据报送流程终审：把审批结果回写到报表生成记录的说明字段 */
    private void onDataReportCompleted(WorkflowCompletedEvent event) {
        if (!"APPROVED".equals(event.getResult()) && !"REJECTED".equals(event.getResult())) return;
        String bizId = event.getBizId();
        if (bizId == null || !bizId.contains("|")) return;
        String[] parts = bizId.split("\\|", 2);
        String modelId = parts[0];
        String period = parts[1];
        List<SysReportGeneration> records = generationMapper.selectList(new QueryWrapper<SysReportGeneration>()
                .eq("MODEL_ID", modelId).eq("PERIOD", period));
        if (records == null) return;
        String tag = "APPROVED".equals(event.getResult()) ? "数据报送审批通过" : "数据报送审批驳回";
        for (SysReportGeneration g : records) {
            String old = g.getMessage() == null ? "" : g.getMessage();
            String msg = (old.length() > 800 ? old.substring(0, 800) : old) + "；" + tag
                    + (event.getOpinion() == null ? "" : "：" + event.getOpinion());
            g.setMessage(msg.length() > 2000 ? msg.substring(0, 2000) : msg);
            g.setUpdateTime(LocalDateTime.now());
            generationMapper.updateById(g);
        }
    }
}
