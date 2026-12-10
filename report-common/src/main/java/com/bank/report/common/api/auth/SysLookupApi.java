package com.bank.report.common.api.auth;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 系统管理对外提供的基础查询契约。
 *
 * 设计意图：
 * 报送、审批、门户等业务服务都需要「按 ID 查用户姓名」「按角色码查人员」「按机构查名称」
 * 这类基础信息。拆成独立服务后，这些数据在 report-sys 的库里，
 * 不能再直接注入 SysUserMapper。
 *
 * 契约刻意设计成「批量 + 只读 + 无业务语义」的最小集合：
 *   - 批量：避免 N+1 的远程调用（这是微服务拆分后最常见的性能事故）
 *   - 只读：跨服务的写操作必须走明确的业务 API，不能靠这个接口偷写
 *   - 无业务语义：只返回 DTO/Map，不返回 SysUser 实体，避免实体字段变更波及多个服务
 *
 * 单体阶段由本地实现直接查库；拆出 report-sys 后换成 Feign 客户端实现，
 * 调用方代码不用改——这是这个接口存在的最大价值。
 */
public interface SysLookupApi {

    /** 批量查用户：userId -> 展示名（realName 优先，其次 username） */
    Map<String, String> userNames(List<String> userIds);

    /**
     * 批量查用户所属机构：userId -> orgId。
     * 单独开一个方法而不是返回整个 UserBrief，是因为调用方常常只要这一步
     * （例如「把经办人所在机构补进机构名映射」），传完整对象纯属浪费带宽。
     */
    Map<String, String> userOrgIds(List<String> userIds);

    /** 单个用户基础信息；不存在返回 null */
    UserBrief getUser(String userId);

    /**
     * 批量查用户简要信息：userId -> UserBrief。
     * 审批流在「按角色解析审批人」时需要同时拿到姓名与机构，用这个一次取回，
     * 避免先 userNames 再 getUser 的两次往返。
     */
    Map<String, UserBrief> users(List<String> userIds);

    /** 批量查机构：orgId -> 机构名称 */
    Map<String, String> orgNames(List<String> orgIds);

    /** 单个机构基础信息；不存在返回 null */
    OrgBrief getOrg(String orgId);

    /** 按角色编码查用户 ID 列表 */
    List<String> userIdsOfRoles(List<String> roleCodes);

    /** 按角色编码查用户 ID 列表（仅取任一角色匹配，去重） */
    Set<String> userIdSetOfRoles(List<String> roleCodes);

    /**
     * 查启用且可见的菜单/功能权限节点（门户构建菜单树用）。
     *
     * @param excludeCodes 需要排除的权限码，可传 null；
     *                     放在服务端过滤而不是让门户取回全量再筛，
     *                     是因为排除规则属于「系统管理对权限语义的定义」
     */
    List<PermBrief> visiblePermissions(List<String> excludeCodes);

    /**
     * 确保权限节点存在，并授予超级管理员（幂等）。
     *
     * 语义是「upsert + 授权」，不是单纯的 insert：
     *   - 按 permCode 查，存在则更新名称/状态/可见性，不存在则新建；
     *   - 顺带保证 SUPER_ADMIN 拥有该权限，否则超管会看不到自己刚配的模块。
     *
     * 为什么不拆成「查/建/授权」三个方法让调用方组合：
     * 这三个动作必须在一个事务里完成，分开调用会出现「节点建了但没授权，
     * 超管看菜单缺一块」的中间态。跨服务后三个远程调用更不可能保证原子性。
     *
     * @param spec 节点定义（permCode 必填）
     * @return 节点 ID
     */
    String ensurePermission(PermSpec spec);

    /** 权限节点定义，用于 ensurePermission */
    class PermSpec {
        private String parentId;
        private String permCode;
        private String permName;
        private String permType;
        private String menuPath;
        private String icon;
        private Integer sortNo;
        private Integer visibleFlag;
        private Integer status;

        public String getParentId() {
            return parentId;
        }

        public void setParentId(String parentId) {
            this.parentId = parentId;
        }

        public String getPermCode() {
            return permCode;
        }

        public void setPermCode(String permCode) {
            this.permCode = permCode;
        }

        public String getPermName() {
            return permName;
        }

        public void setPermName(String permName) {
            this.permName = permName;
        }

        public String getPermType() {
            return permType;
        }

        public void setPermType(String permType) {
            this.permType = permType;
        }

        public String getMenuPath() {
            return menuPath;
        }

        public void setMenuPath(String menuPath) {
            this.menuPath = menuPath;
        }

        public String getIcon() {
            return icon;
        }

        public void setIcon(String icon) {
            this.icon = icon;
        }

        public Integer getSortNo() {
            return sortNo;
        }

        public void setSortNo(Integer sortNo) {
            this.sortNo = sortNo;
        }

        public Integer getVisibleFlag() {
            return visibleFlag;
        }

        public void setVisibleFlag(Integer visibleFlag) {
            this.visibleFlag = visibleFlag;
        }

        public Integer getStatus() {
            return status;
        }

        public void setStatus(Integer status) {
            this.status = status;
        }
    }

    /** 权限节点简要信息 */
    class PermBrief {        private String id;
        private String parentId;
        private String permCode;
        private String permName;
        private String permType;
        private String menuPath;
        private String componentPath;
        private String icon;
        private Integer sortNo;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getParentId() {
            return parentId;
        }

        public void setParentId(String parentId) {
            this.parentId = parentId;
        }

        public String getPermCode() {
            return permCode;
        }

        public void setPermCode(String permCode) {
            this.permCode = permCode;
        }

        public String getPermName() {
            return permName;
        }

        public void setPermName(String permName) {
            this.permName = permName;
        }

        public String getPermType() {
            return permType;
        }

        public void setPermType(String permType) {
            this.permType = permType;
        }

        public String getMenuPath() {
            return menuPath;
        }

        public void setMenuPath(String menuPath) {
            this.menuPath = menuPath;
        }

        public String getComponentPath() {
            return componentPath;
        }

        public void setComponentPath(String componentPath) {
            this.componentPath = componentPath;
        }

        public String getIcon() {
            return icon;
        }

        public void setIcon(String icon) {
            this.icon = icon;
        }

        public Integer getSortNo() {
            return sortNo;
        }

        public void setSortNo(Integer sortNo) {
            this.sortNo = sortNo;
        }
    }

    /** 用户简要信息：只放跨服务确实需要的字段，不要转发完整实体 */    class UserBrief {
        private String userId;
        private String username;
        private String realName;
        private String orgId;
        private String orgCode;

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getRealName() {
            return realName;
        }

        public void setRealName(String realName) {
            this.realName = realName;
        }

        public String getOrgId() {
            return orgId;
        }

        public void setOrgId(String orgId) {
            this.orgId = orgId;
        }

        public String getOrgCode() {
            return orgCode;
        }

        public void setOrgCode(String orgCode) {
            this.orgCode = orgCode;
        }
    }

    /** 机构简要信息 */
    class OrgBrief {
        private String orgId;
        private String orgCode;
        private String orgName;
        private String parentId;

        public String getOrgId() {
            return orgId;
        }

        public void setOrgId(String orgId) {
            this.orgId = orgId;
        }

        public String getOrgCode() {
            return orgCode;
        }

        public void setOrgCode(String orgCode) {
            this.orgCode = orgCode;
        }

        public String getOrgName() {
            return orgName;
        }

        public void setOrgName(String orgName) {
            this.orgName = orgName;
        }

        public String getParentId() {
            return parentId;
        }

        public void setParentId(String parentId) {
            this.parentId = parentId;
        }
    }
}
