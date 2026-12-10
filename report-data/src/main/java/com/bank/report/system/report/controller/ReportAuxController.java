package com.bank.report.system.report.controller;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.report.entity.DataChange;
import com.bank.report.system.report.mapper.DataChangeMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/** 报送辅助查询：数据变更。
 *  文件查询已迁至 /api/file（FileController），差错查询已迁至 /api/monitor/error（ErrorHandleController）。 */
@RestController
@RequestMapping("/api/report")
public class ReportAuxController {

    @Autowired private DataChangeMapper changeMapper;

    @GetMapping("/change/page")
    @RequirePermission("report:batch:list")
    public Result<PageResult<DataChange>> changes(@RequestParam String batchId,
                                                  @RequestParam(defaultValue = "1") int pageNum,
                                                  @RequestParam(defaultValue = "20") int pageSize) {
        return Result.ok(PageResult.of(changeMapper.selectPage(new Page<>(pageNum, pageSize),
                new QueryWrapper<DataChange>().eq("BATCH_ID", batchId).orderByDesc("CREATE_TIME"))));
    }
}
