package com.bank.report.system.schedule.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时扫描到期计划并触发作业
 */
@Component
public class JobScheduleRunner {

    @Autowired
    private JobPlanService jobPlanService;

    @Scheduled(initialDelayString = "${schedule.scan.initial-delay-ms:15000}", fixedDelayString = "${schedule.scan.fixed-delay-ms:30000}")
    public void scanDuePlans() {
        jobPlanService.runDuePlans();
    }
}
