package com.bank.report.system.metadata.service.impl;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.metadata.entity.MetaRule;
import com.bank.report.system.metadata.entity.MetaRuleHistory;
import com.bank.report.system.metadata.mapper.MetaRuleHistoryMapper;
import com.bank.report.system.metadata.mapper.MetaRuleMapper;
import com.bank.report.system.metadata.service.MetaRuleService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class MetaRuleServiceImpl extends ServiceImpl<MetaRuleMapper, MetaRule> implements MetaRuleService {

    @Autowired private MetaRuleHistoryMapper historyMapper;

    @Override
    public List<MetaRuleHistory> history(String ruleId) {
        return historyMapper.selectList(new QueryWrapper<MetaRuleHistory>()
                .eq("RULE_ID", ruleId).orderByDesc("ARCHIVE_TIME"));
    }

    /** 新增时校验必填项与编号唯一性；每次修改前归档旧版本，并递增版本号 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean saveOrUpdate(MetaRule entity) {
        if (entity == null) return false;
        MetaRule old = StringUtils.hasText(entity.getId()) ? getById(entity.getId()) : null;
        validate(entity, old == null);
        if (old != null) {
            archive(old);
            entity.setVersion(nextVersion(old.getVersion()));
        } else if (!StringUtils.hasText(entity.getVersion())) {
            entity.setVersion("1.0");
        }
        boolean saved = super.saveOrUpdate(entity);
        MetaLookupApiImpl.invalidateAll();
        return saved;
    }

    private void validate(MetaRule entity, boolean create) {
        if (!StringUtils.hasText(entity.getModuleId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择所属模块");
        }
        if (!StringUtils.hasText(entity.getRuleCode())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入规则编号");
        }
        if (!StringUtils.hasText(entity.getRuleName())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入规则名称");
        }
        if (!StringUtils.hasText(entity.getRuleLevel())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择规则类型");
        }
        if (!StringUtils.hasText(entity.getExpression())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入规则表达式");
        }
        if (!StringUtils.hasText(entity.getErrorLevel())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择预警级别");
        }
        if (create && count(new QueryWrapper<MetaRule>()
                .eq("MODULE_ID", entity.getModuleId())
                .eq("RULE_CODE", entity.getRuleCode())
                .eq("DELETED", 0)) > 0) {
            throw new BusinessException(ResultCode.DATA_EXISTS, "规则编号已存在：" + entity.getRuleCode());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteRules(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请先选择要删除的规则");
        }
        List<MetaRule> rules = listByIds(ids);
        if (rules.isEmpty()) return false;
        List<String> ruleIds = new java.util.ArrayList<>();
        for (MetaRule rule : rules) {
            ruleIds.add(rule.getId());
        }
        removeByIds(ruleIds);
        historyMapper.delete(new QueryWrapper<MetaRuleHistory>().in("RULE_ID", ruleIds));
        MetaLookupApiImpl.invalidateAll();
        return true;
    }

    private void archive(MetaRule old) {
        MetaRuleHistory h = new MetaRuleHistory();
        h.setRuleId(old.getId());
        h.setRuleCode(old.getRuleCode());
        h.setRuleName(old.getRuleName());
        h.setModuleId(old.getModuleId());
        h.setModelId(old.getModelId());
        h.setRuleLevel(old.getRuleLevel());
        h.setTargetField(old.getTargetField());
        h.setExpression(old.getExpression());
        h.setErrorMessage(old.getErrorMessage());
        h.setErrorLevel(old.getErrorLevel());
        h.setPriority(old.getPriority());
        h.setScriptType(old.getScriptType());
        h.setVersion(old.getVersion());
        h.setRuleDesc(old.getRuleDesc());
        h.setStatus(old.getStatus());
        h.setRemark(old.getRemark());
        LoginUser user = UserContext.get();
        h.setArchiveBy(user == null ? "SYSTEM" : user.getUserId());
        h.setArchiveTime(LocalDateTime.now());
        historyMapper.insert(h);
    }

    /** 1.0 -> 1.1；非数字版本回退为 1.0 + 时间戳后 4 位 */
    private String nextVersion(String current) {
        if (!StringUtils.hasText(current)) return "1.0";
        String[] parts = current.split("\\.");
        try {
            if (parts.length == 2) {
                int major = Integer.parseInt(parts[0]);
                int minor = Integer.parseInt(parts[1]);
                return major + "." + (minor + 1);
            }
            return (Integer.parseInt(current) + 1) + ".0";
        } catch (NumberFormatException e) {
            return "1.0." + Long.toString(System.currentTimeMillis()).substring(9);
        }
    }
}
