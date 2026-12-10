package com.bank.report.system.report.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.report.dto.DataQuery;
import com.bank.report.system.report.dto.DataSaveRequest;
import com.bank.report.system.report.dto.ExportFile;
import com.bank.report.system.report.dto.InitialCompareVO;
import com.bank.report.system.report.dto.InitialQuery;
import com.bank.report.system.report.dto.ReportTodoQuery;
import com.bank.report.system.report.dto.RecordCountCompareQuery;
import com.bank.report.system.report.dto.RecordCountCompareVO;
import com.bank.report.system.report.dto.ReportQuery;
import com.bank.report.system.report.dto.ReportTodoViewVO;
import com.bank.report.system.report.dto.TodoAddRequest;
import com.bank.report.system.report.dto.TodoDeleteRequest;
import com.bank.report.system.report.dto.TodoSaveRequest;

import java.util.List;
import java.util.Map;

public interface ReportDataService {

    PageResult<Map<String, Object>> page(DataQuery query);

    /**
     * 待办中按「模型 + 期次」查看报表数据（数据由存储过程按 LOAD_DT 产出，BATCH_ID 为空）。
     * 权限：超管 / 该流程实例的任务处理人 / 拥有该表 QUERY 权限。
     */
    ReportTodoViewVO todoView(ReportTodoQuery query);

    /**
     * 待办报表数据修改保存：按行 ID + LOAD_DT 更新 _R 表业务字段，并将校验状态重置为未校验。
     * 权限：超管 / 表级填报权限。
     */
    int todoSave(TodoSaveRequest request);

    /**
     * 待办报表数据新增单条：按模型 + 期次向 _R 表插入一行，并将校验状态重置为未校验。
     * 权限：超管 / 表级填报权限。
     */
    int todoAdd(TodoAddRequest request);

    /**
     * 删除单条报表数据（逻辑删除），并将校验状态重置为未校验。
     * 权限：超管 / 表级填报权限。
     */
    int todoDelete(TodoDeleteRequest request);

    /** 报表查询：按报表名称 + 期数范围 + 机构 + 字段关键字多条件查询 */
    ReportTodoViewVO query(ReportQuery query);

    /** 记录数比对：同一张报表两个期次的数据行数 */
    RecordCountCompareVO countCompare(RecordCountCompareQuery query);

    /** 初始数据：按报表 + 期数 + 机构查询 _L 跑批完成态数据 */
    ReportTodoViewVO initialView(InitialQuery query);

    /** 初始数据与同期同表报送数据（_R）的字段级差异 */
    InitialCompareVO initialCompare(InitialQuery query);

    /** 将当期报送数据恢复为跑批完成态：_L 全量覆盖 _R */
    int initialReset(InitialQuery query);

    /**
     * 批量下载报表数据：单张报表导出 Excel，多张打包为 zip。
     * 权限：任务处理人 / 超管 / 拥有该表 QUERY 权限。
     */
    ExportFile exportTasks(List<String> taskIds);

    Map<String, Object> detail(String batchId, String modelId, String dataId);

    String save(DataSaveRequest request);

    void delete(String batchId, String modelId, String dataId);

    /** 确保业务表包含批次所需的系统列 */
    void ensureSystemColumns(String modelId);
}
