package com.bank.report.sys.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 图形验证码响应
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CaptchaVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 验证码是否启用；false 时前端隐藏验证码输入 */
    private boolean enabled;

    /** 验证码标识，登录时原样回传 */
    private String captchaId;

    /** data:image/png;base64,... */
    private String image;

    /** 有效期（秒） */
    private int expireSeconds;
}
