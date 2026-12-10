package com.bank.report.common.constant;

/**
 * 公共常量
 */
public final class CommonConstants {

    private CommonConstants() {
    }

    /** 超级管理员角色编码，拥有全部权限，不受数据权限约束 */
    public static final String SUPER_ADMIN_ROLE = "SUPER_ADMIN";

    /** 根节点机构编码 */
    public static final String ROOT_ORG_CODE = "ROOT";

    /** 机构路径分隔符 */
    public static final String ORG_PATH_SEPARATOR = "/";

    /** 状态码：启用 */
    public static final Integer STATUS_ENABLED = 1;

    /** 状态码：停用 */
    public static final Integer STATUS_DISABLED = 0;

    /** 是否：是 */
    public static final Integer YES = 1;

    /** 是否：否 */
    public static final Integer NO = 0;

    /** 数据权限范围：全部 */
    public static final String DATA_SCOPE_ALL = "ALL";

    /** 数据权限范围：本机构及下级 */
    public static final String DATA_SCOPE_ORG_CHILD = "ORG_CHILD";

    /** 数据权限范围：本机构 */
    public static final String DATA_SCOPE_ORG = "ORG";

    /** 数据权限范围：仅本人 */
    public static final String DATA_SCOPE_SELF = "SELF";

    /** 缓存键前缀 */
    public static final String CACHE_PREFIX = "report:system:";
}
