package com.bank.report.system.schedule.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.schedule.dto.ExecutionQuery;
import com.bank.report.system.schedule.dto.JobQuery;
import com.bank.report.system.schedule.entity.SysJob;
import com.bank.report.system.schedule.entity.SysJobExecution;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;
import java.util.Map;

public interface JobService extends IService<SysJob> {

    PageResult<SysJob> page(JobQuery query);

    List<String> categories();

    List<Map<String, Object>> javaHandlers();

    void saveJob(SysJob job);

    void deleteJob(String id);

    void toggle(String id, Integer status);

    String execute(String jobId);

    String execute(String jobId, String paramOverride);

    String execute(String jobId, String planId, String triggerType);

    String execute(String jobId, String planId, String triggerType, String runId, String period);

    String execute(String jobId, String planId, String triggerType, String runId, String period, String paramDefOverride);

    PageResult<SysJobExecution> executions(ExecutionQuery query);
}
