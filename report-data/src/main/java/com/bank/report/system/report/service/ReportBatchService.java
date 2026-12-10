package com.bank.report.system.report.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.report.dto.BatchCreateRequest;
import com.bank.report.system.report.dto.BatchQuery;
import com.bank.report.system.report.dto.TransitionRequest;
import com.bank.report.system.report.entity.ReportBatch;
import com.bank.report.system.report.entity.ReportStatus;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

public interface ReportBatchService extends IService<ReportBatch> {

    String create(BatchCreateRequest request);

    PageResult<ReportBatch> page(BatchQuery query);

    void transition(TransitionRequest request);

    List<ReportStatus> statusFlow(String batchId);

    /** 状态常量 */
    String STATUS_DRAFT = "DRAFT";
    String STATUS_SUBMITTED = "SUBMITTED";
    String STATUS_APPROVED = "APPROVED";
    String STATUS_REJECTED = "REJECTED";
    String STATUS_REPORTED = "REPORTED";
    String STATUS_ERROR = "ERROR";
}
