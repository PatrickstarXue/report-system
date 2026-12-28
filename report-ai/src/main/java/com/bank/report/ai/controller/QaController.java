package com.bank.report.ai.controller;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.ai.dto.SceneResultVO;
import com.bank.report.ai.service.QaService;
import com.bank.report.common.api.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 知识问答（M4） */
@RestController
@RequirePermission("ai:use")
@RequestMapping("/api/ai/qa")
public class QaController {

    @Autowired private QaService qaService;

    @GetMapping("/docs")
    public Result<List<Map<String, Object>>> docs() {
        return Result.ok(qaService.docs());
    }

    @PostMapping("/doc")
    public Result<Map<String, Object>> addDoc(@RequestBody Map<String, String> body) {
        return Result.ok(qaService.addDoc(body.get("docName"), body.get("docType"),
                body.get("content"), body.get("remark")));
    }

    @DeleteMapping("/doc/{docId}")
    public Result<Void> removeDoc(@PathVariable("docId") String docId) {
        qaService.removeDoc(docId);
        return Result.ok();
    }

    @PostMapping("/ask")
    public Result<SceneResultVO> ask(@RequestBody Map<String, String> body) {
        return Result.ok(qaService.ask(body.get("question")));
    }
}
