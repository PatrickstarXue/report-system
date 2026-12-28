package com.bank.report.system.schedule.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.schedule.dto.MonitorQuery;
import com.bank.report.system.schedule.entity.SysJobExecution;
import com.bank.report.system.schedule.entity.SysJobPlanRun;

import java.util.List;

public interface ScheduleMonitorService {

    PageResult<SysJobPlanRun> planRuns(MonitorQuery query);

    List<SysJobExecution> runExecutions(String runId);

    void rerunPlan(String runId);

    void batchRerunPlans(List<String> ids);

    void deletePlanRun(String id);

    void batchDeletePlanRuns(List<String> ids);

    PageResult<SysJobExecution> jobExecutions(MonitorQuery query);

    void rerunJob(String executionId);

    void batchRerunJobs(List<String> ids);

    void deleteJobExecution(String id);

    void batchDeleteJobExecutions(List<String> ids);
}
