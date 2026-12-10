package com.bank.report.ai.service;

import com.bank.report.ai.dto.BriefModuleVO;
import com.bank.report.ai.dto.BriefVO;

import java.util.List;

/**
 * 报送简报：把当期各模块进度、校验未通过、待办积压聚合成结构化数据，
 * 交给模型写一段给管理层看的简报，并把结果缓存到 SYS_AI_INSIGHT。
 */
public interface BriefService {

    /** 当期进度快照（不调模型，纯 SQL 聚合），用于页面展示与提示词输入 */
    BriefVO snapshot();

    /** 读取已缓存的简报；没有则 exists=false，但仍带回当期快照 */
    BriefVO latest();

    /** 重新生成简报并覆盖缓存 */
    BriefVO generate();

    /** 把快照渲染成提示词里的模块描述文本 */
    String renderModules(List<BriefModuleVO> modules);
}
