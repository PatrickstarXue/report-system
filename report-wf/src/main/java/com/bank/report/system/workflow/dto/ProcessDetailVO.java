package com.bank.report.system.workflow.dto;

import com.bank.report.system.workflow.entity.*;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

@Data
public class ProcessDetailVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private WfInstance instance;
    /** 实例所用版本的全部流程节点（按 SORT_NO 升序），用于前端绘制完整流程图 */
    private List<WfNode> nodes = new ArrayList<>();
    private List<WfTask> tasks = new ArrayList<>();
    private List<WfOpinion> opinions = new ArrayList<>();
    private List<WfHistory> history = new ArrayList<>();
    /** 节点 nodeCode -> 该节点候选处理人姓名列表 */
    private Map<String, List<String>> nodeUsers = new LinkedHashMap<>();
}
