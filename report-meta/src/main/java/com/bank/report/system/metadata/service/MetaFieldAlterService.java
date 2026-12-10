package com.bank.report.system.metadata.service;

import com.bank.report.system.metadata.entity.MetaField;
import com.bank.report.system.metadata.entity.MetaModel;

/** 字段定义变更：同步维护物理表结构（GBase 的 _R/_L 双表、DM 单表） */
public interface MetaFieldAlterService {

    /** 新增业务字段：写元数据 + ALTER 物理表。返回是否物理表已同步（GBase 离线时 false） */
    boolean addField(MetaField field, MetaModel model);

    /** 加长字段：仅允许增大长度，写元数据 + ALTER 物理表。返回是否物理表已同步 */
    boolean extendField(MetaField field, MetaModel model, int newLength);
}
