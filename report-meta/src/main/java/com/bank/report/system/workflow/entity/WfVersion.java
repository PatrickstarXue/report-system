package com.bank.report.system.workflow.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_WF_VERSION")
public class WfVersion extends BaseEntity {
    private String defId;
    private String versionNo;
    private Integer nodeCount;
    private String status;
    private LocalDateTime publishTime;
    private String description;
}
