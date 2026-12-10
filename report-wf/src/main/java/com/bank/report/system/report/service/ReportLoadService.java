package com.bank.report.system.report.service;

import java.util.List;
import java.util.Map;

/**
 * GBase 业务库：跑批数据落 LOAD 表 + 调用数据加工存储过程产出 REPORT 表当期数据。
 * 存储过程只带数据日期参数、内部写死样例数据，按 LOAD_DT 先删后插幂等覆盖；
 * 调用后用普通 UPDATE 把本批数据挂到当前 batchId（LOAD→REPORT 装载不走存储过程）。
 */
public interface ReportLoadService {

    /**
     * 模拟跑批：按元数据字段生成 rows 行当期数据写入 LOAD 表，再调用加工过程产出 REPORT 表数据。
     *
     * @return 实际产出 REPORT 表的行数
     */
    int loadPeriod(String batchId, String modelId, String loadId, int rows);

    /**
     * 导入真实跑批数据：把给定的数据行写入 LOAD 表，再调用加工过程产出 REPORT 表数据。
     *
     * @return 实际产出 REPORT 表的行数
     */
    int importRows(String batchId, String modelId, String loadId, List<Map<String, Object>> rows);

    /**
     * 仅调用数据加工存储过程：按数据日期写死产出当期报表数据，并挂到当前批次。
     *
     * @param dataDate 数据日期 yyyy-MM-dd
     */
    int callProcedure(String batchId, String modelId, String dataDate);

    /**
     * 无批次调用数据加工存储过程：报表生成使用，仅产出当期数据，不挂批次。
     *
     * @param dataDate 数据日期 yyyy-MM-dd
     * @return 当期报表行数
     */
    int callProcedure(String modelId, String dataDate);
}
