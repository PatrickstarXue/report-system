package com.bank.report.system.validation.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.report.dto.ExportFile;
import com.bank.report.system.report.gateway.ValidationGateway;
import com.bank.report.system.validation.dto.RealtimeRequest;
import com.bank.report.system.validation.dto.PeriodValidationRequest;
import com.bank.report.system.validation.dto.PeriodValidationResult;
import com.bank.report.system.validation.dto.ResultQuery;
import com.bank.report.system.validation.dto.ValidationFailureVO;
import com.bank.report.system.validation.dto.ValidationQuery;
import com.bank.report.system.validation.dto.ValidationResultVO;
import com.bank.report.system.validation.dto.ValidationRunRequest;
import com.bank.report.system.validation.entity.ValidationResult;
import com.bank.report.system.validation.entity.ValidationTask;

import java.util.List;

/**
 * 统一校验引擎服务：五级规则体系中的字段级/行内/表间/跨期已实现，跨模块预留
 */
public interface ValidationService {

    /** 批量全量校验（同步执行，返回任务结果） */
    ValidationTask run(ValidationRunRequest request);

    PageResult<ValidationTask> taskPage(ValidationQuery query);

    PageResult<ValidationResultVO> resultPage(ResultQuery query);

    /** 单条数据实时校验（返回本次校验发现的问题） */
    List<ValidationResult> realtime(RealtimeRequest request);

    /** 查询某条数据最近一次实时校验结果 */
    List<ValidationResult> realtimeResults(String dataId);

    /** 处理校验结果：FIXED / IGNORED / OPEN */
    void handle(String resultId, String status);

    /** 提交前校验：执行批量校验并返回错误级问题，供批次提交流程阻断 */
    List<ValidationGateway.ValidationIssue> validateForSubmit(String batchId, String modelId);

    /**
     * 按「报表 + 期次」校验（不依赖报送批次，数据由存储过程按 LOAD_DT 产出）。
     * ERROR + WARN 均判为 FAILED，并更新 SYS_REPORT_GENERATION.VALIDATION_STATUS。
     */
    List<PeriodValidationResult> runForPeriods(PeriodValidationRequest request);

    /** 查询某报表某期次校验未通过的明细（ERROR + WARN） */
    List<ValidationResult> periodFailures(String modelId, String period);

    /**
     * 校验不通过明细：某条校验结果对应规则命中的全部数据行。
     * 规则口径为「满足表达式即校验不通过」，故可直接定位不通过记录。
     */
    ValidationFailureVO validationFailures(String resultId);

    /** 导出校验不通过明细（Excel） */
    ExportFile exportFailures(String resultId);

    /** 当前模块已有报表数据的期次（倒序），供校验结果页期数筛选 */
    List<String> periods(String moduleId);
}
