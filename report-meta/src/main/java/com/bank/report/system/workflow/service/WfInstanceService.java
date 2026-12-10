package com.bank.report.system.workflow.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.workflow.dto.InstanceQuery;
import com.bank.report.system.workflow.dto.ProcessDetailVO;
import com.bank.report.system.workflow.entity.WfInstance;
import com.baomidou.mybatisplus.extension.service.IService;

public interface WfInstanceService extends IService<WfInstance> {

    /** 按流程编码发起流程，返回流程实例ID */
    String start(String defCode, String bizId, String bizType, String title, String operatorId, String operatorName);

    /** 按指定版本发起流程（模块自定义审批快照），返回流程实例ID */
    String startWithVersion(String defCode, String versionId, String bizId, String bizType, String title,
                            String operatorId, String operatorName);

    ProcessDetailVO detail(String instanceId);

    PageResult<WfInstance> page(InstanceQuery query);

    WfInstance currentByBiz(String bizId);

    void cancel(String instanceId, String reason);
}
