package com.bank.report.system.report.gateway;

/**
 * 通知网关：默认空实现
 */
public interface NotificationGateway {

    void notify(String batchId, String event, String message);
}
