package com.bank.report.system.metadata.service;

import com.bank.report.system.metadata.entity.MetaRule;
import com.bank.report.system.metadata.entity.MetaRuleHistory;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

public interface MetaRuleService extends IService<MetaRule> {

    /** 规则历史版本，按归档时间倒序 */
    List<MetaRuleHistory> history(String ruleId);

    /** 批量删除规则（逻辑删除），同时清理其历史版本 */
    boolean deleteRules(List<String> ids);
}
