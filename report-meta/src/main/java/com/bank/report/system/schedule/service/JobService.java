package com.bank.report.system.schedule.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.schedule.dto.ExecutionQuery;
import com.bank.report.system.schedule.dto.JobQuery;
import com.bank.report.system.schedule.entity.SysJob;
import com.bank.report.system.schedule.entity.SysJobExecution;
import com.baomidou.mybatisplus.extension.service.IService;

public interface JobService extends IService<SysJob> {

    PageResult<SysJob> page(JobQuery query);

    void saveJob(SysJob job);

    void deleteJob(String id);

    void toggle(String id, Integer status);

    String execute(String jobId);

    String execute(String jobId, String planId, String triggerType);

    PageResult<SysJobExecution> executions(ExecutionQuery query);
}
