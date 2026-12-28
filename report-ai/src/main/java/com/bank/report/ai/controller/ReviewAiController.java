package com.bank.report.ai.controller;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.ai.dto.SceneResultVO;
import com.bank.report.ai.service.ReviewAiService;
import com.bank.report.common.api.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 审批预审（M3） */
@RestController
@RequirePermission("ai:use")
@RequestMapping("/api/ai/review")
public class ReviewAiController {

    @Autowired private ReviewAiService reviewAiService;

    /** 有生成记录的报表 + 期次 */
    @GetMapping("/options")
    public Result<List<Map<String, Object>>> options() {
        return Result.ok(reviewAiService.options());
    }

    @GetMapping("/latest")
    public Result<SceneResultVO> latest(@RequestParam("modelId") String modelId,
                                        @RequestParam("period") String period) {
        return Result.ok(reviewAiService.latest(modelId, period));
    }

    @PostMapping("/analyze")
    public Result<SceneResultVO> analyze(@RequestParam("modelId") String modelId,
                                         @RequestParam("period") String period) {
        return Result.ok(reviewAiService.analyze(modelId, period));
    }
}
