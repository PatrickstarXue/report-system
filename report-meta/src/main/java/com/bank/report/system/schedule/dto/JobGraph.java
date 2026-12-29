package com.bank.report.system.schedule.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 计划的多作业编排 DAG 定义 */
@Data
public class JobGraph {
    private List<GraphNode> nodes = new ArrayList<>();
    private List<GraphEdge> edges = new ArrayList<>();

    @Data
    public static class GraphNode {
        private String id;
        private String jobId;
        private Integer x;
        private Integer y;
        /** 节点级参数覆盖（JSON 数组），为空时沿用作业定义 paramDef */
        private String paramDef;
    }

    @Data
    public static class GraphEdge {
        private String from;
        private String to;
    }
}
