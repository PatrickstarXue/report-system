package com.bank.report.ai.controller;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.ai.dto.SceneResultVO;
import com.bank.report.ai.service.ChangePlanService;
import com.bank.report.common.api.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 新规变更拆解（M5） */
@RestController
@RequirePermission("ai:use")
@RequestMapping("/api/ai/change")
public class ChangePlanController {

    @Autowired private ChangePlanService changePlanService;

    @GetMapping("/modules")
    public Result<List<Map<String, Object>>> modules() {
        return Result.ok(changePlanService.modules());
    }

    @GetMapping("/plans")
    public Result<List<Map<String, Object>>> plans(@RequestParam(value = "moduleId", required = false) String moduleId,
                                                   @RequestParam(value = "status", required = false) String status) {
        return Result.ok(changePlanService.plans(moduleId, status));
    }

    @PostMapping("/analyze")
    public Result<SceneResultVO> analyze(@RequestBody Map<String, String> body) {
        return Result.ok(changePlanService.analyze(body.get("moduleId"), body.get("document")));
    }

    /** 人工确认/驳回，AI 不自动改元数据 */
    @PostMapping("/plan/{planId}/confirm")
    public Result<Void> confirm(@PathVariable("planId") String planId,
                                @RequestParam("status") String status) {
        changePlanService.confirm(planId, status);
        return Result.ok();
    }
}
