package com.bank.report.system.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.util.List;

/**
 * 表级权限授予请求：一个角色对若干报表模型的操作权限
 */
@Data
public class ModelPermissionGrantRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "角色ID不能为空")
    private String roleId;

    /** 每项 = 一个报表模型 + 勾选的操作权限（GENERATE/FILL/QUERY/APPROVE） */
    private List<Item> items;

    @Data
    public static class Item implements Serializable {
        private String modelId;
        private List<String> actions;
    }
}
