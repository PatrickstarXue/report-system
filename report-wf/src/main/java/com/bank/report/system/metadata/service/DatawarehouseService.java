package com.bank.report.system.metadata.service;

import com.bank.report.system.metadata.dto.DatawarehouseExecuteRequest;
import com.bank.report.system.metadata.dto.DatawarehouseExecuteVO;
import com.bank.report.system.metadata.entity.DatawarehouseStrategy;
import com.baomidou.mybatisplus.extension.service.IService;

public interface DatawarehouseService extends IService<DatawarehouseStrategy> {

    /** 按策略 ID 执行已保存策略（仅允许访问白名单内的 RPT_ 业务表），SELECT 最多返回 100 条 */
    DatawarehouseExecuteVO execute(DatawarehouseExecuteRequest request);

    /** 新增或更新策略，返回策略 ID */
    String saveStrategy(DatawarehouseStrategy strategy);
}
