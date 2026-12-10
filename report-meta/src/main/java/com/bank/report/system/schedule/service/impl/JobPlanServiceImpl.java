package com.bank.report.system.schedule.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.system.schedule.dto.PlanQuery;
import com.bank.report.system.schedule.mapper.SysJobPlanMapper;
import com.bank.report.system.schedule.entity.SysJob;
import com.bank.report.system.schedule.entity.SysJobPlan;
import com.bank.report.system.schedule.service.JobPlanService;
import com.bank.report.system.schedule.service.JobService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class JobPlanServiceImpl extends ServiceImpl<SysJobPlanMapper, SysJobPlan> implements JobPlanService {

    private static final Logger log = LoggerFactory.getLogger(JobPlanServiceImpl.class);
    private static final Set<String> FREQ_TYPES = new HashSet<>(Arrays.asList("DAILY", "MONTHLY"));
    private final Set<String> running = ConcurrentHashMap.newKeySet();

    @Autowired private JobService jobService;

    @Override
    public PageResult<SysJobPlan> page(PlanQuery query) {
        QueryWrapper<SysJobPlan> w = new QueryWrapper<>();
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            w.and(x -> x.like("PLAN_NAME", kw).or().like("PLAN_CODE", kw));
        }
        if (StringUtils.hasText(query.getJobId())) w.eq("JOB_ID", query.getJobId());
        if (query.getStatus() != null) w.eq("STATUS", query.getStatus());
        w.orderByDesc("CREATE_TIME");
        IPage<SysJobPlan> p = page(new Page<>(query.getPageNum(), query.getPageSize()), w);
        return PageResult.of(p);
    }

    @Override
    public void savePlan(SysJobPlan plan) {
        if (!StringUtils.hasText(plan.getPlanCode())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入计划编码");
        }
        if (!StringUtils.hasText(plan.getPlanName())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入计划名称");
        }
        if (!StringUtils.hasText(plan.getJobId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择关联作业");
        }
        SysJob job = jobService.getById(plan.getJobId());
        if (job == null) throw new BusinessException(ResultCode.DATA_NOT_FOUND, "关联作业不存在");
        SysJobPlan exists = getOne(new QueryWrapper<SysJobPlan>()
                .eq("PLAN_CODE", plan.getPlanCode().trim())
                .ne(StringUtils.hasText(plan.getId()), "ID", plan.getId())
                .last("LIMIT 1"));
        if (exists != null) throw new BusinessException(ResultCode.DATA_EXISTS, "计划编码已存在");
        validateFreq(plan);
        plan.setPlanCode(plan.getPlanCode().trim());
        if (plan.getStatus() == null) plan.setStatus(0);
        if (Integer.valueOf(1).equals(plan.getStatus())) {
            plan.setNextRunTime(computeNext(plan, LocalDateTime.now()));
        }
        saveOrUpdate(plan);
    }

    @Override
    public void toggle(String id, Integer status) {
        SysJobPlan plan = getById(id);
        if (plan == null) throw new BusinessException(ResultCode.DATA_NOT_FOUND, "计划不存在");
        int target = status == null ? 0 : status;
        plan.setStatus(target);
        if (target == 1) {
            validateFreq(plan);
            plan.setNextRunTime(computeNext(plan, LocalDateTime.now()));
        }
        updateById(plan);
    }

    @Override
    public void runDuePlans() {
        LocalDateTime now = LocalDateTime.now();
        List<SysJobPlan> plans = list(new QueryWrapper<SysJobPlan>()
                .eq("STATUS", 1)
                .isNotNull("NEXT_RUN_TIME")
                .le("NEXT_RUN_TIME", now));
        for (SysJobPlan plan : plans) {
            if (!running.add(plan.getId())) continue;
            try {
                if (plan.getEndTime() != null && now.isAfter(plan.getEndTime())) {
                    plan.setStatus(0);
                    updateById(plan);
                    continue;
                }
                jobService.execute(plan.getJobId(), plan.getId(), "SCHEDULE");
                plan.setLastRunTime(now);
            } catch (Exception e) {
                log.warn("Scheduled job plan {} failed: {}", plan.getPlanCode(), e.getMessage());
            } finally {
                plan.setNextRunTime(computeNext(plan, LocalDateTime.now()));
                updateById(plan);
                running.remove(plan.getId());
            }
        }
    }

    private void validateFreq(SysJobPlan plan) {
        String freq = plan.getFreqType() == null ? "" : plan.getFreqType().trim().toUpperCase();
        if (!FREQ_TYPES.contains(freq)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "频率类型仅支持按日(DAILY)、按月(MONTHLY)");
        }
        plan.setFreqType(freq);
        if (!StringUtils.hasText(plan.getRunTime())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请配置执行时刻（HH:mm）");
        }
        try {
            LocalTime.parse(plan.getRunTime());
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "执行时刻格式应为 HH:mm");
        }
        if ("MONTHLY".equals(freq)) {
            Integer day = plan.getDayOfMonth();
            if (day == null || day < 1 || day > 31) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "按月执行需指定每月第几天（1-31）");
            }
        } else {
            plan.setDayOfMonth(null);
        }
        // 按日/按月不再使用间隔与 CRON 配置
        plan.setIntervalValue(null);
        plan.setCronExpression(null);
    }

    private LocalDateTime computeNext(SysJobPlan plan, LocalDateTime base) {
        LocalDateTime from = base;
        if (plan.getStartTime() != null && from.isBefore(plan.getStartTime())) from = plan.getStartTime();
        LocalTime time;
        try {
            time = LocalTime.parse(plan.getRunTime());
        } catch (Exception e) {
            log.warn("Invalid run time for plan {}, fallback 02:30", plan.getPlanCode());
            time = LocalTime.of(2, 30);
        }
        String freq = plan.getFreqType() == null ? "DAILY" : plan.getFreqType().toUpperCase();
        if ("MONTHLY".equals(freq)) {
            int day = plan.getDayOfMonth() == null ? 1 : plan.getDayOfMonth();
            LocalDate month = from.toLocalDate();
            LocalDate candidateDate = month.withDayOfMonth(Math.min(day, month.lengthOfMonth()));
            LocalDateTime candidate = LocalDateTime.of(candidateDate, time);
            if (!candidate.isAfter(from)) {
                LocalDate nextMonth = month.plusMonths(1);
                candidateDate = nextMonth.withDayOfMonth(Math.min(day, nextMonth.lengthOfMonth()));
                candidate = LocalDateTime.of(candidateDate, time);
            }
            return candidate;
        }
        LocalDateTime candidate = LocalDateTime.of(LocalDate.from(from), time);
        return candidate.isAfter(from) ? candidate : candidate.plusDays(1);
    }
}
