package com.bank.report.system.schedule.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.schedule.dto.JobGraph;
import com.bank.report.system.schedule.dto.PlanQuery;
import com.bank.report.system.schedule.entity.SysJob;
import com.bank.report.system.schedule.entity.SysJobExecution;
import com.bank.report.system.schedule.entity.SysJobPlan;
import com.bank.report.system.schedule.entity.SysJobPlanRun;
import com.bank.report.system.schedule.mapper.SysJobExecutionMapper;
import com.bank.report.system.schedule.mapper.SysJobPlanMapper;
import com.bank.report.system.schedule.mapper.SysJobPlanRunMapper;
import com.bank.report.system.schedule.service.JobPlanService;
import com.bank.report.system.schedule.service.JobService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class JobPlanServiceImpl extends ServiceImpl<SysJobPlanMapper, SysJobPlan> implements JobPlanService {

    private static final Logger log = LoggerFactory.getLogger(JobPlanServiceImpl.class);
    private static final Set<String> FREQ_TYPES = new HashSet<>(Arrays.asList("DAILY", "MONTHLY"));
    private static final DateTimeFormatter PERIOD_DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter PERIOD_MONTH = DateTimeFormatter.ofPattern("yyyyMM");
    private final Set<String> running = ConcurrentHashMap.newKeySet();
    private final ExecutorService dagExecutor = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "schedule-dag-worker");
        t.setDaemon(true);
        return t;
    });

    @Autowired private JobService jobService;
    @Autowired private SysJobPlanRunMapper runMapper;
    @Autowired private SysJobExecutionMapper executionMapper;
    @Autowired private ObjectMapper objectMapper;

    @Override
    public PageResult<SysJobPlan> page(PlanQuery query) {
        QueryWrapper<SysJobPlan> w = new QueryWrapper<>();
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            w.and(x -> x.like("PLAN_NAME", kw).or().like("PLAN_CODE", kw));
        }
        if (StringUtils.hasText(query.getJobId())) {
            String jid = query.getJobId();
            List<SysJobPlan> all = list(new QueryWrapper<SysJobPlan>().select("ID", "JOB_ID", "GRAPH_DEF"));
            List<String> matched = new ArrayList<>();
            for (SysJobPlan plan : all) {
                if (jid.equals(plan.getJobId()) || graphReferences(plan.getGraphDef(), jid)) {
                    matched.add(plan.getId());
                }
            }
            if (matched.isEmpty()) return PageResult.of(new Page<>(query.getPageNum(), query.getPageSize()));
            w.in("ID", matched);
        }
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
        JobGraph graph = parseGraph(plan);
        if (graph.getNodes().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请至少编排一个作业");
        }
        List<String> jobIds = new ArrayList<>();
        for (JobGraph.GraphNode node : graph.getNodes()) jobIds.add(node.getJobId());
        List<SysJob> jobs = jobService.listByIds(jobIds);
        if (jobs.size() != new HashSet<>(jobIds).size()) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "编排中存在不存在的作业");
        }
        topologicalLevels(graph);
        plan.setGraphDef(toJson(graph));
        plan.setJobId(graph.getNodes().get(0).getJobId());

        SysJobPlan exists = getOne(new QueryWrapper<SysJobPlan>()
                .eq("PLAN_CODE", plan.getPlanCode().trim())
                .ne(StringUtils.hasText(plan.getId()), "ID", plan.getId())
                .last("LIMIT 1"));
        if (exists != null) throw new BusinessException(ResultCode.DATA_EXISTS, "计划编码已存在");
        validateFreq(plan);
        plan.setPlanCode(plan.getPlanCode().trim());
        if (plan.getStatus() == null) plan.setStatus(0);
        plan.setNextRunTime(Integer.valueOf(1).equals(plan.getStatus()) ? computeNext(plan, LocalDateTime.now()) : null);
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
        } else {
            plan.setNextRunTime(null);
        }
        updateById(plan);
    }

    @Override
    public String execute(String planId) {
        SysJobPlan plan = getById(planId);
        if (plan == null) throw new BusinessException(ResultCode.DATA_NOT_FOUND, "计划不存在");
        if (!running.add(plan.getId())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该计划正在执行中，请稍后重试");
        }
        try {
            String runId = runPlan(plan, "MANUAL", LocalDateTime.now());
            update(new LambdaUpdateWrapper<SysJobPlan>()
                    .eq(SysJobPlan::getId, plan.getId())
                    .set(SysJobPlan::getLastRunTime, LocalDateTime.now())
                    .set(SysJobPlan::getUpdateTime, LocalDateTime.now()));
            return runId;
        } finally {
            running.remove(plan.getId());
        }
    }

    @Override
    public String copy(String planId) {
        SysJobPlan src = getById(planId);
        if (src == null) throw new BusinessException(ResultCode.DATA_NOT_FOUND, "计划不存在");
        SysJobPlan copy = new SysJobPlan();
        copy.setPlanCode(uniqueCode(src.getPlanCode()));
        copy.setPlanName(src.getPlanName() + "（副本）");
        copy.setJobId(src.getJobId());
        copy.setGraphDef(src.getGraphDef());
        copy.setFreqType(src.getFreqType());
        copy.setRunTime(src.getRunTime());
        copy.setDayOfMonth(src.getDayOfMonth());
        copy.setStartTime(src.getStartTime());
        copy.setEndTime(src.getEndTime());
        copy.setStatus(0);
        copy.setRemark(src.getRemark());
        save(copy);
        return copy.getId();
    }

    private String uniqueCode(String base) {
        String seed = (base == null ? "PLAN" : base) + "_COPY";
        String candidate = seed;
        int i = 1;
        while (getOne(new QueryWrapper<SysJobPlan>().eq("PLAN_CODE", candidate).last("LIMIT 1")) != null) {
            candidate = seed + i++;
            if (i > 100) throw new BusinessException(ResultCode.DATA_EXISTS, "复制计划编码冲突，请手动修改");
        }
        return candidate;
    }

    @Override
    public void runDuePlans() {
        try {
            LocalDateTime scanNow = LocalDateTime.now();
            List<SysJobPlan> plans = list(new QueryWrapper<SysJobPlan>()
                    .eq("STATUS", 1)
                    .isNotNull("NEXT_RUN_TIME")
                    .le("NEXT_RUN_TIME", scanNow));
            for (SysJobPlan plan : plans) {
                if (!running.add(plan.getId())) continue;
                try {
                    try {
                        LocalDateTime now = LocalDateTime.now();
                        if (plan.getEndTime() != null && now.isAfter(plan.getEndTime())) {
                            update(new LambdaUpdateWrapper<SysJobPlan>()
                                    .eq(SysJobPlan::getId, plan.getId())
                                    .eq(SysJobPlan::getStatus, 1)
                                    .le(SysJobPlan::getNextRunTime, plan.getNextRunTime())
                                    .set(SysJobPlan::getStatus, 0)
                                    .set(SysJobPlan::getUpdateTime, now));
                            continue;
                        }
                        LocalDateTime next = computeNext(plan, now);
                        int claimed = baseMapper.update(null, new LambdaUpdateWrapper<SysJobPlan>()
                                .eq(SysJobPlan::getId, plan.getId())
                                .eq(SysJobPlan::getStatus, 1)
                                .le(SysJobPlan::getNextRunTime, plan.getNextRunTime())
                                .set(SysJobPlan::getNextRunTime, next)
                                .set(SysJobPlan::getUpdateTime, now));
                        if (claimed == 0) continue;
                        plan.setNextRunTime(next);
                        try {
                            runPlan(plan, "SCHEDULE", now);
                            update(new LambdaUpdateWrapper<SysJobPlan>()
                                    .eq(SysJobPlan::getId, plan.getId())
                                    .set(SysJobPlan::getLastRunTime, now)
                                    .set(SysJobPlan::getUpdateTime, LocalDateTime.now()));
                        } catch (Exception e) {
                            log.warn("Scheduled job plan {} execution failed: {}", plan.getPlanCode(), e.getMessage());
                        }
                    } finally {
                        running.remove(plan.getId());
                    }
                } catch (Exception e) {
                    log.warn("Scheduled job plan {} failed: {}", plan.getPlanCode(), e.getMessage());
                }
            }
        } catch (Exception e) {
            log.error("Scan due job plans failed: {}", e.getMessage(), e);
        }
    }

    /** 创建计划运行实例并按 DAG 分层调度：同层并行、层间串行 */
    private String runPlan(SysJobPlan plan, String triggerType, LocalDateTime baseTime) {
        JobGraph graph = parseGraph(plan);
        List<List<JobGraph.GraphNode>> levels = topologicalLevels(graph);
        Map<String, SysJob> jobMap = new HashMap<>();
        List<String> ids = new ArrayList<>();
        for (JobGraph.GraphNode n : graph.getNodes()) ids.add(n.getJobId());
        for (SysJob j : jobService.listByIds(ids)) jobMap.put(j.getId(), j);

        String period = computePeriod(plan.getFreqType(), baseTime);
        LocalDateTime start = LocalDateTime.now();
        LoginUser user = UserContext.get();
        SysJobPlanRun run = new SysJobPlanRun();
        run.setPlanId(plan.getId());
        run.setPlanName(plan.getPlanName());
        run.setPeriod(period);
        run.setFreqType(plan.getFreqType());
        run.setStatus("RUNNING");
        run.setTotalJobs(graph.getNodes().size());
        run.setDoneJobs(0);
        run.setTriggerType(triggerType);
        run.setGraphSnapshot(plan.getGraphDef());
        run.setStartTime(start);
        run.setOperatorId(user == null ? null : user.getUserId());
        run.setOperatorName(user == null ? "SYSTEM" : user.getRealName());
        runMapper.insert(run);

        AtomicInteger done = new AtomicInteger(0);
        List<String> errors = Collections.synchronizedList(new ArrayList<>());
        boolean aborted = false;
        for (List<JobGraph.GraphNode> level : levels) {
            if (aborted) {
                markSkipped(level, jobMap, plan, run, period, triggerType, user);
                continue;
            }
            List<Future<?>> futures = new ArrayList<>();
            for (JobGraph.GraphNode node : level) {
                futures.add(dagExecutor.submit(() -> {
                    SysJob job = jobMap.get(node.getJobId());
                    String name = job == null ? node.getJobId() : job.getJobName();
                    try {
                        jobService.execute(node.getJobId(), plan.getId(), triggerType, run.getId(), period, node.getParamDef());
                        done.incrementAndGet();
                    } catch (Exception e) {
                        errors.add(name + ": " + (e.getMessage() == null ? e.toString() : e.getMessage()));
                    }
                }));
            }
            for (Future<?> future : futures) {
                try {
                    future.get();
                } catch (Exception e) {
                    errors.add("作业线程异常: " + e.getMessage());
                }
            }
            run.setDoneJobs(done.get());
            runMapper.updateById(run);
            if (!errors.isEmpty()) aborted = true;
        }
        run.setDoneJobs(done.get());
        run.setEndTime(LocalDateTime.now());
        run.setCostMs(Duration.between(start, run.getEndTime()).toMillis());
        run.setStatus(errors.isEmpty() ? "SUCCESS" : "FAILED");
        run.setMessage(errors.isEmpty() ? "执行成功" : truncate(String.join("；", errors)));
        runMapper.updateById(run);
        return run.getId();
    }

    private void markSkipped(List<JobGraph.GraphNode> level, Map<String, SysJob> jobMap,
                             SysJobPlan plan, SysJobPlanRun run, String period,
                             String triggerType, LoginUser user) {
        for (JobGraph.GraphNode node : level) {
            SysJob job = jobMap.get(node.getJobId());
            SysJobExecution ex = new SysJobExecution();
            ex.setJobId(node.getJobId());
            ex.setJobName(job == null ? node.getJobId() : job.getJobName());
            ex.setJobType(job == null ? null : job.getJobType());
            ex.setPlanId(plan.getId());
            ex.setRunId(run.getId());
            ex.setPeriod(period);
            ex.setTriggerType(triggerType);
            ex.setStatus("NOT_RUN");
            ex.setCostMs(0L);
            ex.setMessage("前序作业失败，未执行");
            ex.setOperatorId(user == null ? null : user.getUserId());
            ex.setOperatorName(user == null ? "SYSTEM" : user.getRealName());
            executionMapper.insert(ex);
        }
    }

    private boolean graphReferences(String graphDef, String jobId) {
        if (!StringUtils.hasText(graphDef)) return false;
        try {
            JobGraph graph = objectMapper.readValue(graphDef, JobGraph.class);
            return graph.getNodes() != null && graph.getNodes().stream()
                    .anyMatch(n -> jobId.equals(n.getJobId()));
        } catch (Exception e) {
            return graphDef.contains(jobId);
        }
    }

    private JobGraph parseGraph(SysJobPlan plan) {
        if (!StringUtils.hasText(plan.getGraphDef()) && StringUtils.hasText(plan.getJobId())) {
            JobGraph graph = new JobGraph();
            JobGraph.GraphNode node = new JobGraph.GraphNode();
            node.setId("n1");
            node.setJobId(plan.getJobId());
            graph.getNodes().add(node);
            return graph;
        }
        if (!StringUtils.hasText(plan.getGraphDef())) return new JobGraph();
        try {
            JobGraph graph = objectMapper.readValue(plan.getGraphDef(), JobGraph.class);
            if (graph.getNodes() == null) graph.setNodes(new ArrayList<>());
            if (graph.getEdges() == null) graph.setEdges(new ArrayList<>());
            Set<String> ids = new HashSet<>();
            for (JobGraph.GraphNode node : graph.getNodes()) {
                if (!StringUtils.hasText(node.getId()) || !StringUtils.hasText(node.getJobId())) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "作业编排节点缺少作业ID");
                }
                if (!ids.add(node.getId())) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "作业编排节点ID重复");
                }
            }
            for (JobGraph.GraphEdge edge : graph.getEdges()) {
                if (!ids.contains(edge.getFrom()) || !ids.contains(edge.getTo())) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "作业连线引用了不存在的节点");
                }
            }
            return graph;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "作业编排定义格式错误");
        }
    }

    private String toJson(JobGraph graph) {
        try {
            return objectMapper.writeValueAsString(graph);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "作业编排序列化失败");
        }
    }

    /** 拓扑分层；同层节点无依赖可并行，存在环则报错 */
    private List<List<JobGraph.GraphNode>> topologicalLevels(JobGraph graph) {
        Map<String, JobGraph.GraphNode> byId = new LinkedHashMap<>();
        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, List<String>> adj = new HashMap<>();
        for (JobGraph.GraphNode n : graph.getNodes()) {
            byId.put(n.getId(), n);
            inDegree.put(n.getId(), 0);
            adj.put(n.getId(), new ArrayList<>());
        }
        for (JobGraph.GraphEdge e : graph.getEdges()) {
            if (!byId.containsKey(e.getFrom()) || !byId.containsKey(e.getTo())) continue;
            if (e.getFrom().equals(e.getTo())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "作业不能连接自身");
            }
            adj.get(e.getFrom()).add(e.getTo());
            inDegree.put(e.getTo(), inDegree.get(e.getTo()) + 1);
        }
        List<List<JobGraph.GraphNode>> levels = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        while (visited.size() < byId.size()) {
            List<JobGraph.GraphNode> level = new ArrayList<>();
            for (JobGraph.GraphNode n : graph.getNodes()) {
                if (!visited.contains(n.getId()) && inDegree.get(n.getId()) == 0) level.add(n);
            }
            if (level.isEmpty()) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "作业编排存在循环依赖，请检查连线");
            }
            for (JobGraph.GraphNode n : level) visited.add(n.getId());
            for (JobGraph.GraphNode n : level) {
                for (String next : adj.get(n.getId())) {
                    inDegree.put(next, inDegree.get(next) - 1);
                }
            }
            levels.add(level);
        }
        return levels;
    }

    private String computePeriod(String freqType, LocalDateTime base) {
        return "MONTHLY".equalsIgnoreCase(freqType)
                ? base.format(PERIOD_MONTH) : base.format(PERIOD_DAY);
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

    private String truncate(String value) {
        return value.length() > 4000 ? value.substring(0, 4000) : value;
    }
}
