package com.bank.report.sys.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 机构树节点
 */
@Data
public class OrgTreeNode implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String parentId;
    private String orgCode;
    private String orgName;
    private String orgType;
    private String orgPath;
    private Integer status;
    private Integer sortNo;
    private List<OrgTreeNode> children = new ArrayList<>();
}
