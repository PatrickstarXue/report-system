package com.bank.report.ai.controller;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.ai.dto.BriefVO;
import com.bank.report.ai.service.BriefService;
import com.bank.report.common.api.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 报送简报（M1）。
 *
 * 数据由 SQL 聚合，模型只负责把结构化进度写成文字；
 * 结果缓存到 SYS_AI_INSIGHT，页面可随时查看上一次简报。
 */
@RestController
@RequirePermission("ai:use")
@RequestMapping("/api/ai/brief")
public class BriefController {

    @Autowired private BriefService briefService;

    /** 当期进度快照 + 已缓存的简报（不调模型） */
    @GetMapping("/latest")
    public Result<BriefVO> latest() {
        return Result.ok(briefService.latest());
    }

    /** 重新生成简报并覆盖缓存 */
    @PostMapping("/generate")
    public Result<BriefVO> generate() {
        return Result.ok(briefService.generate());
    }
}
