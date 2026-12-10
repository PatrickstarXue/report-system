package com.bank.report.sys.service;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/** 上游系统字典：xls/zip 上传解析入库、在线查看。 */
public interface UpstreamDictService {

    /** 上传单个 xls/xlsx，sysName 为上游系统名 */
    Map<String, Object> uploadSingle(MultipartFile file, String sysName);

    /** 批量上传 zip：每个 xls/xlsx 文件名（去扩展名）作为系统名 */
    List<Map<String, Object>> uploadZip(MultipartFile zip);

    /** 上游系统列表（按系统名聚合成下拉） */
    List<String> systems();

    /** 某系统的文件列表 */
    List<Map<String, Object>> files(String sysName);

    /** 某文件的 sheet 列表 */
    List<Map<String, Object>> sheets(String fileId);

    /** 某文件某 sheet 的行数据 */
    List<Map<String, Object>> rows(String fileId, String sheetName, Integer limit);

    /** 删除文件及其行数据 */
    void delete(String fileId);
}
