package com.bank.report.sys.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 新增/编辑机构请求
 */
@Data
public class OrgSaveRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    /** 上级机构ID，根节点为 0 */
    @NotBlank(message = "上级机构不能为空")
    private String parentId;

    @NotBlank(message = "机构编码不能为空")
    private String orgCode;

    @NotBlank(message = "机构名称不能为空")
    private String orgName;

    private String orgType;

    private Integer sortNo;

    private Integer status;

    private String leader;

    private String phone;

    private String remark;
}
