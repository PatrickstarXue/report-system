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

    private static final String TAG_APPROVED = "数据报送审批通过";
    private static final String TAG_REJECTED = "数据报送审批驳回";

    /** 数据报送流程终审：审批结果回写说明字段；重复审批只保留最新一条结论，意见为空时不追加冒号 */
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
        String tag = "APPROVED".equals(event.getResult()) ? TAG_APPROVED : TAG_REJECTED;
        String opinion = event.getOpinion() == null ? "" : event.getOpinion().trim();
        for (SysReportGeneration g : records) {
            String msg = composeMessage(g.getMessage(), tag, opinion);
            if (msg.equals(g.getMessage())) continue;
            g.setMessage(msg);
            g.setUpdateTime(LocalDateTime.now());
            generationMapper.updateById(g);
        }
    }

    /** 剥离已有审批段后仅保留一条最新结论；历史重复追加的数据在此一并收敛 */
    static String composeMessage(String old, String tag, String opinion) {
        String base = old == null ? "" : old;
        int cutApproved = base.indexOf("；" + TAG_APPROVED);
        int cutRejected = base.indexOf("；" + TAG_REJECTED);
        int cut = cutApproved < 0 ? cutRejected : (cutRejected < 0 ? cutApproved : Math.min(cutApproved, cutRejected));
        if (cut >= 0) {
            base = base.substring(0, cut);
        } else if (base.startsWith(TAG_APPROVED) || base.startsWith(TAG_REJECTED)) {
            base = "";
        }
        base = base.trim();
        if (base.length() > 800) base = base.substring(0, 800);
        String op = opinion == null ? "" : opinion.trim();
        String seg = tag + (op.isEmpty() ? "" : "：" + op);
        String msg = base.isEmpty() ? seg : base + "；" + seg;
        return msg.length() > 2000 ? msg.substring(0, 2000) : msg;
    }
}
