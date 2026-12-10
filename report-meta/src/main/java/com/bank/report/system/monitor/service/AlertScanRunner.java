package com.bank.report.system.monitor.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 预警定时扫描：默认每 30 分钟一次，可通过配置开关关闭。
 *
 * <p>幂等由 AlertScanService 保证（同指标同对象未关闭则不重复生成），
 * 因此定时扫描可安全重复执行。</p>
 */
@Component
public class AlertScanRunner {

    private static final Logger log = LoggerFactory.getLogger(AlertScanRunner.class);

    @Autowired private AlertScanService alertScanService;

    @Scheduled(initialDelayString = "${monitor.alert.initial-delay-ms:60000}",
               fixedDelayString = "${monitor.alert.fixed-delay-ms:1800000}")
    public void scheduledScan() {
        if (!enabled) return;
        try {
            Map<String, Object> r = alertScanService.scan("SYSTEM");
            log.info("预警定时扫描完成，批次={}，新增={}", r.get("scanBatch"), r.get("totalCreated"));
        } catch (Exception e) {
            log.warn("预警定时扫描失败: {}", e.getMessage());
        }
    }

    @org.springframework.beans.factory.annotation.Value("${monitor.alert.scheduled-enabled:true}")
    private boolean enabled;
}
