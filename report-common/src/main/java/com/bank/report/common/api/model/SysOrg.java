package com.bank.report.common.api.model;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 机构表（多级机构树）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_org")
public class SysOrg extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 上级机构ID，根节点为 0 */
    private String parentId;

    /** 机构编码，全局唯一 */
    private String orgCode;

    /** 机构名称 */
    private String orgName;

    /** 机构类型：BANK 总行 / BRANCH 分行 / SUBBRANCH 支行 */
    private String orgType;

    /** 机构路径，如 /ROOT/001/001001，用于行级数据权限 */
    private String orgPath;

    /** 排序号 */
    private Integer sortNo;

    /** 状态：1 启用 0 停用 */
    private Integer status;

    /** 负责人 */
    private String leader;

    /** 联系电话 */
    private String phone;

    private String remark;
}
