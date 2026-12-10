package com.bank.report.ai.service;

import com.bank.report.ai.dto.SceneResultVO;

import java.util.List;
import java.util.Map;

/**
 * 知识问答（M4）。
 *
 * 先按关键词从 SYS_AI_CHUNK 检索资料片段，再把片段连同问题交给模型，
 * 要求只依据资料作答并标注来源；检索不到资料时直接返回「无资料」，不调模型。
 */
public interface QaService {

    /** 知识库文档列表 */
    List<Map<String, Object>> docs();

    /** 新增文档（文本直接入库并自动分块） */
    Map<String, Object> addDoc(String docName, String docType, String content, String remark);

    /** 删除文档（软删，同时清掉分块） */
    void removeDoc(String docId);

    /** 提问 */
    SceneResultVO ask(String question);
}
