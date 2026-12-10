package com.bank.report.sys.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 权限树节点
 */
@Data
public class PermissionTreeNode implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String parentId;
    private String permCode;
    private String permName;
    private String permType;
    private String menuPath;
    private String componentPath;
    private String icon;
    private Integer sortNo;
    private Boolean checked;
    private List<PermissionTreeNode> children = new ArrayList<>();
}
