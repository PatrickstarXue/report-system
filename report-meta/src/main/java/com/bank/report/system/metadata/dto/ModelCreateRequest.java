package com.bank.report.system.metadata.dto;

import com.bank.report.system.metadata.entity.MetaModel;
import lombok.Data;

/** 新增报表模型：模型元数据 + 初始建表要素 */
@Data
public class ModelCreateRequest {
    private MetaModel model;
    /** 模块英文简称，用于派生表名/过程名；为空时从表名推导 */
    private String shortName;
    /** 是否在建表时生成默认加工存储过程；默认 true */
    private Boolean initProcedure;
}
