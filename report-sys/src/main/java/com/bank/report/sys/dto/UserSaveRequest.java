package com.bank.report.sys.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import java.io.Serializable;

/**
 * 新增/编辑用户请求
 */
@Data
public class UserSaveRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 编辑时必填，新增时为空 */
    private String id;

    @NotBlank(message = "登录账号不能为空")
    @Pattern(regexp = "^[a-zA-Z0-9_.-]{3,32}$", message = "登录账号格式不正确")
    private String username;

    /** 新增时必填；编辑时为空表示不修改密码 */
    private String password;

    @NotBlank(message = "姓名不能为空")
    private String realName;

    @NotBlank(message = "所属机构不能为空")
    private String orgId;

    private String userType;

    @Pattern(regexp = "^$|^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$", message = "邮箱格式不正确")
    private String email;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String mobile;

    /** 证件号，明文传入，服务端 SM4 加密后落库 */
    private String idCard;

    private Integer status;

    private String dataScope;

    private String remark;
}
