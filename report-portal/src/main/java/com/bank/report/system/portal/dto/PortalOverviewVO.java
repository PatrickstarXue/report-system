package com.bank.report.system.portal.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 报送全景（领导视图）聚合结果 */
@Data
public class PortalOverviewVO {

    private List<ModuleVO> modules = new ArrayList<>();
    private StatsVO stats = new StatsVO();

    @Data
    public static class StatsVO {
        private int moduleCount;
        private int modelCount;
        private int completedModules;
        private int activeModules;
        private int notStartedModules;
    }

    @Data
    public static class ModuleVO {
        private String moduleId;
        private String moduleCode;
        private String moduleName;
        private String regulator;
        private String regulatorLabel;
        private String reportCycle;
        private String cycleLabel;
        private String deadline;
        private String respRole;
        private String remark;
        /** 责任部门：负责人所在机构（去重） */
        private List<String> deptNames = new ArrayList<>();

        /** 当前期次（8 位 YYYYMMDD） */
        private String period;
        /** 报送内容：报表名称清单 */
        private List<String> modelNames = new ArrayList<>();
        private int modelCount;

        private List<PersonVO> owners = new ArrayList<>();
        private List<PersonVO> fillers = new ArrayList<>();
        private List<PersonVO> approvers = new ArrayList<>();

        /** NOT_STARTED/GENERATING/OPERATING/REVIEWING/COMPLETED/FAILED/PARTIAL */
        private String status;
        private String statusLabel;
        private int generatedCount;
        private int completedCount;
        private int operatingCount;
        private int reviewingCount;
        private int failedCount;
    }

    @Data
    public static class PersonVO {
        private String userId;
        private String name;
        private String mobile;
        private String email;
        private String orgId;
        private String orgName;
    }
}
