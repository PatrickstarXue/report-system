package com.bank.report.sys.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.bank.report.sys.entity.SysDictItem;
import com.bank.report.sys.entity.SysDictType;

import java.util.List;

/**
 * 数据字典服务
 */
public interface SysDictService extends IService<SysDictItem> {

    List<SysDictType> types();

    /** 按字典编码查询启用的字典项，按排序号升序 */
    List<SysDictItem> items(String dictCode);

    void saveType(SysDictType type);

    void saveItem(SysDictItem item);

    void deleteType(String id);

    void deleteItem(String id);
}
