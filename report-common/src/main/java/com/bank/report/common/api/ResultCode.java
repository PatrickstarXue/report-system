package com.bank.report.common.api;

/**
 * 统一响应码
 */
public enum ResultCode {

    SUCCESS(0, "操作成功"),
    PARAM_ERROR(400, "参数校验失败"),
    UNAUTHORIZED(401, "未登录或登录已失效"),
    FORBIDDEN(403, "无权限访问"),
    NOT_FOUND(404, "资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方式不支持"),
    TOO_MANY_REQUESTS(429, "请求过于频繁，请稍后再试"),

    BUSINESS_ERROR(1000, "业务处理失败"),
    LOGIN_FAILED(1001, "用户名或密码错误"),
    ACCOUNT_DISABLED(1002, "账号已被禁用"),
    ACCOUNT_LOCKED(1003, "账号已被锁定"),
    PASSWORD_ERROR(1004, "原密码错误"),
    PASSWORD_WEAK(1005, "密码不符合复杂度要求"),
    TOKEN_EXPIRED(1006, "登录已过期，请重新登录"),
    DATA_EXISTS(1007, "数据已存在"),
    DATA_NOT_FOUND(1008, "数据不存在"),
    ORG_HAS_CHILD(1009, "机构下存在子机构，无法删除"),
    ORG_HAS_USER(1010, "机构下存在用户，无法删除"),
    ROLE_HAS_USER(1011, "角色已分配用户，无法删除"),
    CAPTCHA_INVALID(1012, "验证码错误或已过期"),

    SYSTEM_ERROR(5000, "系统内部错误"),
    DB_ERROR(5001, "数据库访问异常");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
