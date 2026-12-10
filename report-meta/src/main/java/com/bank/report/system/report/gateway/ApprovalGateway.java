package com.bank.report.system.report.gateway;

/**
 * 审批网关：由统一审批流服务实现，默认空实现直接通过
 */
public interface ApprovalGateway {

    /** 发起审批，返回流程实例ID；默认实现返回 null 表示无需审批 */
    String start(String batchId, String operatorId, String operatorName);

    /** 审批是否通过（默认实现始终通过） */
    default boolean isApproved(String batchId) {
        return true;
    }
}
