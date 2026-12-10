package com.bank.report.system.metadata.service;

import com.bank.report.system.metadata.dto.DatawarehouseExecuteRequest;
import com.bank.report.system.metadata.dto.DatawarehouseExecuteVO;
import com.bank.report.system.metadata.entity.DatawarehouseStrategy;
import com.baomidou.mybatisplus.extension.service.IService;

public interface DatawarehouseService extends IService<DatawarehouseStrategy> {

    /** 按指定数据源执行策略 SQL，SELECT 最多返回 100 条 */
    DatawarehouseExecuteVO execute(DatawarehouseExecuteRequest request);

    /** 新增或更新策略 */
    void saveStrategy(DatawarehouseStrategy strategy);
}
