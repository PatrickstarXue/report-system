package com.bank.report.system.metadata.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.Result;
import com.bank.report.system.metadata.dto.DatawarehouseExecuteRequest;
import com.bank.report.system.metadata.dto.DatawarehouseExecuteVO;
import com.bank.report.system.metadata.entity.DatawarehouseStrategy;
import com.bank.report.system.metadata.service.DatawarehouseService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/datawarehouse")
@RequirePermission("menu:meta:datawarehouse")
public class DatawarehouseController {

    @Autowired private DatawarehouseService strategyService;

    @GetMapping("/strategy/list")
    public Result<List<DatawarehouseStrategy>> list() {
        return Result.ok(strategyService.list(new QueryWrapper<DatawarehouseStrategy>()
                .eq("DELETED", 0).orderByDesc("CREATE_TIME")));
    }

    @PostMapping("/strategy")
    @AuditLog(module = "元数据配置", operation = "保存数据仓库策略", type = "UPDATE")
    public Result<Void> save(@RequestBody DatawarehouseStrategy strategy) {
        strategyService.saveStrategy(strategy);
        return Result.ok();
    }

    @DeleteMapping("/strategy/{id}")
    @AuditLog(module = "元数据配置", operation = "删除数据仓库策略", type = "DELETE")
    public Result<Void> delete(@PathVariable("id") String id) {
        strategyService.removeById(id);
        return Result.ok();
    }

    @PostMapping("/execute")
    @AuditLog(module = "元数据配置", operation = "执行数据仓库策略", type = "QUERY")
    public Result<DatawarehouseExecuteVO> execute(@RequestBody DatawarehouseExecuteRequest request) {
        return Result.ok(strategyService.execute(request));
    }
}
