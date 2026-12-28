package com.bank.report.system.schedule.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.schedule.dto.PlanQuery;
import com.bank.report.system.schedule.entity.SysJobPlan;
import com.baomidou.mybatisplus.extension.service.IService;

public interface JobPlanService extends IService<SysJobPlan> {

    PageResult<SysJobPlan> page(PlanQuery query);

    void savePlan(SysJobPlan plan);

    void toggle(String id, Integer status);

    String execute(String planId);

    String copy(String planId);

    void runDuePlans();
}
