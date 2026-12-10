package com.bank.report.common.api.auth;

import java.util.Set;

/**
 * 按角色加载权限码的窄接口。
 *
 * 为什么需要它：
 * 超管权限码有 134 条、4000+ 字符，而 JWT 本身 5881 字符。
 * 网关如果把这些权限码塞进请求头透传，token + 权限头会超过 Tomcat 的 8KB 请求头上限，
 * Tomcat 直接返回 400 Bad Request，且异常发生在容器层，业务日志里看不到——极难排查。
 *
 * 因此改为：网关只透传「用户ID + 角色」，权限码由下游按角色自行加载并缓存。
 * 这样无论权限有多少条，请求头大小都恒定。
 *
 * 各服务实现本接口，从自己的库（或本地缓存）按角色取权限码。
 * 系统管理服务是权威实现；其他服务在拆库后需自行同步角色-权限视图，
 * 或者改为调用系统管理的内部接口获取。
 */
public interface RolePermissionResolver {

    /**
     * 按角色集合取权限码并集；角色为空时返回空集合（不能返回 null）。
     */
    Set<String> permissionsOfRoles(Set<String> roles);
}
