package com.bank.report.system.portal.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 动态菜单节点
 */
@Data
public class MenuNode implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String code;
    private String name;
    private String type;
    private String path;
    private String icon;
    private Integer sortNo;
    private String moduleId;
    private String moduleCode;
    private String category;
    private String cycleLabel;
    private Boolean allowed = Boolean.TRUE;
    private List<MenuNode> children = new ArrayList<>();
}
