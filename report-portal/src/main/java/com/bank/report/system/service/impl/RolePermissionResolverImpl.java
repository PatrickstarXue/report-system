package com.bank.report.system.service.impl;

import com.bank.report.common.api.auth.RolePermissionResolver;
import com.bank.report.system.mapper.SysUserMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

/**
 * 按角色加载权限码（系统管理服务为权威实现）。
 *
 * 存在的理由：超管的权限码 134 条、约 4151 字符，而它的 JWT 本身 5881 字符，
 * 两者一起透传会超过 Tomcat 的 8KB 请求头上限，下游直接 400。
 * 所以网关只在权限头较短时透传，较长时只透传 X-Roles，由本实现回查。
 *
 * 缓存设计（每一处都是有原因的，改动前请先读）：
 *   1) key 用「角色集合排序后拼接」而不是 Set 本身——
 *      同一个人不同请求拿到的 Set 顺序可能不同，用 Set 当 key 会命中率归零。
 *   2) TTL 5 分钟 + 容量上限 500：一个系统角色数远小于 500，
 *      容量只是防御性设置（防止异常调用导致 key 膨胀）。
 *   3) 【关键】授权变更必须主动失效，不能只靠 TTL。
 *      否则管理员刚给角色加了权限，用户要等最多 5 分钟才生效，
 *      在联调/演示现场会非常尴尬。因此 SysRoleServiceImpl.grantPermissions
 *      调用了本类的 invalidateAll()——这是本缓存唯一正确的失效入口。
 *   4) 缓存空结果：角色存在但没有任何权限时也缓存空集合，
 *      避免对这类请求反复打库（缓存穿透）。
 */
@Service
public class RolePermissionResolverImpl implements RolePermissionResolver {

    private final SysUserMapper sysUserMapper;

    /** key = 排序后的角色码拼接串，value = 权限码集合（不可变） */
    private final Cache<String, Set<String>> cache = Caffeine.newBuilder()
            .maximumSize(500)
            .expireAfterWrite(5, TimeUnit.MINUTES)
            .recordStats()
            .build();

    public RolePermissionResolverImpl(SysUserMapper sysUserMapper) {
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    public Set<String> permissionsOfRoles(Set<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return Collections.emptySet();
        }
        String key = cacheKey(roles);
        return cache.get(key, k -> load(roles));
    }

    /**
     * 清空全部缓存。授权/角色变更后调用。
     *
     * 为什么是全清而不是精确清某几个 key：
     * 一次授权变更会影响「所有拥有该角色的用户」，而 key 是角色组合，
     * 无法穷举出受影响的所有组合。角色总数很少（十几个），
     * 全清的代价是下次请求多一次查询，远小于精确失效的实现复杂度。
     */
    public void invalidateAll() {
        cache.invalidateAll();
    }

    /** 仅供监控/排障：命中率等统计 */
    public String stats() {
        return cache.stats().toString();
    }

    private Set<String> load(Set<String> roles) {
        List<String> codes = sysUserMapper.selectPermissionCodesByRoleCodes(roles);
        if (codes == null || codes.isEmpty()) {
            return Collections.emptySet();
        }
        // 返回不可变集合：调用方可能直接塞进 LoginUser，避免被意外修改
        return Collections.unmodifiableSet(new HashSet<>(codes));
    }

    /** 角色码排序后拼接，保证同一组角色永远得到同一个 key */
    private String cacheKey(Set<String> roles) {
        return String.join(",", new TreeSet<>(roles));
    }
}
