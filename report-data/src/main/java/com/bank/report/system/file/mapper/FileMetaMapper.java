package com.bank.report.system.file.mapper;

import com.bank.report.system.file.entity.FileMeta;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface FileMetaMapper extends BaseMapper<FileMeta> {

    /** 下载计数 +1（不走 updateById，避免覆盖其它字段） */
    @Update("UPDATE SYS_FILE_META SET DOWNLOAD_CNT = NVL(DOWNLOAD_CNT, 0) + 1 WHERE ID = #{id}")
    int increaseDownloadCnt(@Param("id") String id);
}
