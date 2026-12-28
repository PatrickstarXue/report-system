package com.bank.report.ai.controller;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.ai.dto.SceneResultVO;
import com.bank.report.ai.service.ValidationAiService;
import com.bank.report.common.api.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 校验失败归因（M2） */
@RestController
@RequirePermission("ai:use")
@RequestMapping("/api/ai/validation")
public class ValidationAiController {

    @Autowired private ValidationAiService validationAiService;

    /** 有校验未通过记录的报表 + 期次 */
    @GetMapping("/options")
    public Result<List<Map<String, Object>>> options() {
        return Result.ok(validationAiService.options());
    }

    @GetMapping("/latest")
    public Result<SceneResultVO> latest(@RequestParam("modelId") String modelId,
                                        @RequestParam("period") String period) {
        return Result.ok(validationAiService.latest(modelId, period));
    }

    @PostMapping("/analyze")
    public Result<SceneResultVO> analyze(@RequestParam("modelId") String modelId,
                                         @RequestParam("period") String period) {
        return Result.ok(validationAiService.analyze(modelId, period));
    }
}
