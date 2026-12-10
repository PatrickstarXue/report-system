package com.bank.report.system.file.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.file.dto.FileMetaVO;
import com.bank.report.system.file.dto.FileQuery;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;

/** 报送文件管理 */
public interface FileManageService {

    /** 上传并落库，返回新记录 */
    FileMetaVO upload(String moduleId, String period, String fileType, String remark,
                      MultipartFile file) throws IOException;

    PageResult<FileMetaVO> page(FileQuery query);

    FileMetaVO get(String id);

    /** 解析可下载的实体路径，同时累加下载次数 */
    Path resolveForDownload(String id);

    /** 逻辑删除记录，默认同时删实体文件 */
    void delete(String id, boolean removeEntity);

    /** 校验实体文件与库内 SM3 是否一致，回写状态 */
    FileMetaVO verify(String id) throws IOException;
}
