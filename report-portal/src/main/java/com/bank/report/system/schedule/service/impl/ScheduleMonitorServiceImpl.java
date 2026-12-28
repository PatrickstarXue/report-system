package com.bank.report.system.schedule.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.system.schedule.dto.MonitorQuery;
import com.bank.report.system.schedule.entity.SysJobExecution;
import com.bank.report.system.schedule.entity.SysJobPlanRun;
import com.bank.report.system.schedule.mapper.SysJobExecutionMapper;
import com.bank.report.system.schedule.mapper.SysJobPlanRunMapper;
import com.bank.report.system.schedule.service.JobPlanService;
import com.bank.report.system.schedule.service.JobService;
import com.bank.report.system.schedule.service.ScheduleMonitorService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

@Service
public class ScheduleMonitorServiceImpl implements ScheduleMonitorService {

    private static final int MAX_BATCH = 50;

    @Autowired private SysJobPlanRunMapper runMapper;
    @Autowired private SysJobExecutionMapper executionMapper;
    @Autowired private JobPlanService planService;
    @Autowired private JobService jobService;

    @Override
    public PageResult<SysJobPlanRun> planRuns(MonitorQuery query) {
        QueryWrapper<SysJobPlanRun> w = new QueryWrapper<>();
        if (StringUtils.hasText(query.getStatus())) w.eq("STATUS", query.getStatus().trim().toUpperCase());
        if (StringUtils.hasText(query.getPlanId())) w.eq("PLAN_ID", query.getPlanId());
        if (StringUtils.hasText(query.getPeriod())) w.eq("PERIOD", query.getPeriod());
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            w.and(x -> x.like("PLAN_NAME", kw).or().like("PERIOD", kw).or().like("MESSAGE", kw));
        }
        w.orderByDesc("CREATE_TIME");
        IPage<SysJobPlanRun> p = runMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), w);
        return PageResult.of(p);
    }

    @Override
    public List<SysJobExecution> runExecutions(String runId) {
        if (!StringUtils.hasText(runId)) return new ArrayList<>();
        return executionMapper.selectList(new QueryWrapper<SysJobExecution>()
                .eq("RUN_ID", runId).orderByAsc("START_TIME"));
    }

    @Override
    public void rerunPlan(String runId) {
        SysJobPlanRun run = runMapper.selectById(runId);
        if (run == null) throw new BusinessException(ResultCode.DATA_NOT_FOUND, "计划运行记录不存在");
        planService.execute(run.getPlanId());
    }

    @Override
    public void batchRerunPlans(List<String> ids) {
        checkIds(ids);
        int ok = 0;
        List<String> failures = new ArrayList<>();
        for (String id : ids) {
            try { rerunPlan(id); ok++; }
            catch (Exception e) { failures.add(id + ":" + e.getMessage()); }
        }
        if (!failures.isEmpty()) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "成功 " + ok + " 条，失败 " + failures.size() + " 条：" + String.join("；", failures));
        }
    }

    @Override
    public void deletePlanRun(String id) {
        SysJobPlanRun run = runMapper.selectById(id);
        if (run == null) throw new BusinessException(ResultCode.DATA_NOT_FOUND, "计划运行记录不存在");
        runMapper.deleteById(id);
        executionMapper.delete(new QueryWrapper<SysJobExecution>().eq("RUN_ID", id));
    }

    @Override
    public void batchDeletePlanRuns(List<String> ids) {
        checkIds(ids);
        for (String id : ids) {
            runMapper.deleteById(id);
            executionMapper.delete(new QueryWrapper<SysJobExecution>().eq("RUN_ID", id));
        }
    }

    @Override
    public PageResult<SysJobExecution> jobExecutions(MonitorQuery query) {
        QueryWrapper<SysJobExecution> w = new QueryWrapper<>();
        if (StringUtils.hasText(query.getStatus())) w.eq("STATUS", query.getStatus().trim().toUpperCase());
        if (StringUtils.hasText(query.getPlanId())) w.eq("PLAN_ID", query.getPlanId());
        if (StringUtils.hasText(query.getPeriod())) w.eq("PERIOD", query.getPeriod());
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            w.and(x -> x.like("JOB_NAME", kw).or().like("PERIOD", kw).or().like("MESSAGE", kw));
        }
        w.orderByDesc("START_TIME");
        IPage<SysJobExecution> p = executionMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), w);
        return PageResult.of(p);
    }

    @Override
    public void rerunJob(String executionId) {
        SysJobExecution ex = executionMapper.selectById(executionId);
        if (ex == null) throw new BusinessException(ResultCode.DATA_NOT_FOUND, "作业执行记录不存在");
        jobService.execute(ex.getJobId(), ex.getPlanId(), "MANUAL", null, ex.getPeriod());
    }

    @Override
    public void batchRerunJobs(List<String> ids) {
        checkIds(ids);
        int ok = 0;
        List<String> failures = new ArrayList<>();
        for (String id : ids) {
            try { rerunJob(id); ok++; }
            catch (Exception e) { failures.add(id + ":" + e.getMessage()); }
        }
        if (!failures.isEmpty()) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "成功 " + ok + " 条，失败 " + failures.size() + " 条：" + String.join("；", failures));
        }
    }

    @Override
    public void deleteJobExecution(String id) {
        if (executionMapper.selectById(id) == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "作业执行记录不存在");
        }
        executionMapper.deleteById(id);
    }

    @Override
    public void batchDeleteJobExecutions(List<String> ids) {
        checkIds(ids);
        executionMapper.deleteBatchIds(ids);
    }

    private void checkIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请先选择要操作的记录");
        }
        if (ids.size() > MAX_BATCH) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "单次最多操作 " + MAX_BATCH + " 条记录");
        }
    }
}
