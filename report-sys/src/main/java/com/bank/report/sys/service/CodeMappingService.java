package com.bank.report.sys.service;

import com.bank.report.common.api.PageResult;

import java.util.List;
import java.util.Map;

/** 映射字典：码值映射的基础维护。 */
public interface CodeMappingService {

    PageResult<Map<String, Object>> page(Integer pageNum, Integer pageSize, String keyword, String tagSysId, String codeType);

    Map<String, Object> get(String id);

    void save(Map<String, Object> data);

    void delete(String id);
}
