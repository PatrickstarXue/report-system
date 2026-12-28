package com.bank.report.system.schedule.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时扫描到期计划并触发作业
 */
@Component
public class JobScheduleRunner {

    private static final Logger log = LoggerFactory.getLogger(JobScheduleRunner.class);

    @Autowired
    private JobPlanService jobPlanService;

    @Scheduled(initialDelayString = "${schedule.scan.initial-delay-ms:15000}", fixedDelayString = "${schedule.scan.fixed-delay-ms:30000}")
    public void scanDuePlans() {
        try {
            jobPlanService.runDuePlans();
        } catch (Exception e) {
            log.error("Scan due job plans failed: {}", e.getMessage(), e);
        }
    }
}
