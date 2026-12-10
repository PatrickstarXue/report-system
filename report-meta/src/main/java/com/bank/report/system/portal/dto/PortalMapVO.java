package com.bank.report.system.portal.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 总地图聚合视图
 */
@Data
public class PortalMapVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<MenuNode> categories = new ArrayList<>();
}
