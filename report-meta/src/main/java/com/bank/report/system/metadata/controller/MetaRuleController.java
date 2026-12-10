package com.bank.report.system.metadata.controller;

import com.bank.report.common.api.Result;
import com.bank.report.system.metadata.entity.MetaRule;
import com.bank.report.system.metadata.entity.MetaRuleHistory;
import com.bank.report.system.metadata.service.MetaRuleService;
import com.baomidou.mybatisplus.extension.service.IService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/meta/rule")
public class MetaRuleController extends MetaItemController<MetaRule, String> {

    @Autowired
    private MetaRuleService ruleService;

    @Override
    protected IService<MetaRule> service() {
        return ruleService;
    }

    @Override
    protected Class<MetaRule> entityClass() {
        return MetaRule.class;
    }

    @GetMapping("/history")
    public Result<List<MetaRuleHistory>> history(@RequestParam String ruleId) {
        return Result.ok(ruleService.history(ruleId));
    }

    @PostMapping("/batch-delete")
    public Result<Void> batchDelete(@RequestBody List<String> ids) {
        ruleService.deleteRules(ids);
        return Result.ok();
    }
}
