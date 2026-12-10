package com.bank.report.common.api.auth;

import java.util.Set;

/**
 * 表级数据权限的只读契约（供数据/审批域等消费方依赖）。
 *
 * 为什么单独抽出窄接口，而不是直接依赖 report-sys 里的 ModelPermissionService：
 *   1. 原 ModelPermissionService 携带 6 个方法和 2 个 DTO，跨服务消费方只用得到其中 2 个；
 *   2. 拆成微服务后，这个能力要么走 Feign（跨进程），要么走本地实现（同进程），
 *      消费方不应该知道是哪种 —— 依赖窄接口即可，实现由各自的服务装配；
 *   3. 只暴露「查询」，不暴露 grant，从类型上就杜绝了跨域写。
 *
 * 动作编码与原系统保持一致：GENERATE / FILL / QUERY / APPROVE。
 */
public interface ModelPermissionChecker {

    String ACTION_GENERATE = "GENERATE";
    String ACTION_FILL = "FILL";
    String ACTION_QUERY = "QUERY";
    String ACTION_APPROVE = "APPROVE";

    /** 指定用户是否拥有某模型的某操作权限；超管一律放行 */
    boolean has(String userId, String modelId, String action);

    /** 当前登录用户是否拥有某模型的某操作权限 */
    boolean hasCurrent(String modelId, String action);

    /** 指定用户在某模型上拥有的全部操作编码 */
    Set<String> actionsOfUser(String userId, String modelId);

    /** 拥有某模型 APPROVE 权限的用户 ID 集合（审批待办派发用） */
    Set<String> approverUserIds(String modelId);

    /** 拥有某模型 FILL 权限的用户 ID 集合（经办待办派发用） */
    Set<String> fillerUserIds(String modelId);
}
