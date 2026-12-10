package com.bank.report.system.schedule.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_JOB")
public class SysJob extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String jobCode;
    private String jobName;
    private String procName;
    private String paramDef;
    private String dbType;
    private Integer status;
    private String remark;
}
