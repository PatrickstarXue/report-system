package com.bank.report.system.file.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.file.dto.FileMetaVO;
import com.bank.report.system.file.dto.FileQuery;
import com.bank.report.system.file.entity.FileMeta;
import com.bank.report.system.file.mapper.FileMetaMapper;
import com.bank.report.system.file.service.FileManageService;
import com.bank.report.system.file.service.FileStorageService;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class FileManageServiceImpl implements FileManageService {

    /** 单文件上限 100MB —— 报送文件通常为 Excel/XML/CSV，超过此值多半是误传 */
    private static final long MAX_SIZE = 100L * 1024 * 1024;

    private static final Set<String> ALLOWED_TYPES =
            new HashSet<>(Arrays.asList("REPORT", "ATTACH", "PROOF", "OTHER"));

    /** 上传扩展名白名单：仅允许办公文档与数据包，拒绝可执行/可渲染类型（html/svg/js/jsp/exe 等） */
    private static final Set<String> ALLOWED_EXTS = new HashSet<>(Arrays.asList(
            "xls", "xlsx", "csv", "pdf", "xml", "zip"));

    /** 扩展名对应的 MIME 白名单（兼容浏览器上报的通用二进制类型） */
    private static final Map<String, Set<String>> ALLOWED_MIMES = new HashMap<>();

    static {
        String[] generic = {"", "application/octet-stream", "binary/octet-stream"};
        ALLOWED_MIMES.put("xls", mimes(generic, "application/vnd.ms-excel", "application/x-excel", "application/msexcel"));
        ALLOWED_MIMES.put("xlsx", mimes(generic, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        ALLOWED_MIMES.put("csv", mimes(generic, "text/csv", "text/plain", "application/csv", "application/vnd.ms-excel"));
        ALLOWED_MIMES.put("pdf", mimes(generic, "application/pdf", "application/x-pdf"));
        ALLOWED_MIMES.put("xml", mimes(generic, "text/xml", "application/xml", "text/plain"));
        ALLOWED_MIMES.put("zip", mimes(generic, "application/zip", "application/x-zip-compressed", "application/x-zip", "multipart/x-zip"));
    }

    @Autowired private FileMetaMapper fileMetaMapper;
    @Autowired private FileStorageService storageService;
    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private TransactionTemplate transactionTemplate;

    @Override
    public FileMetaVO upload(String moduleId, String period, String fileType, String remark,
                             MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择要上传的文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "文件超过 100MB 上限");
        }
        if (moduleId == null || moduleId.trim().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "缺少所属模块");
        }
        String type = (fileType == null || fileType.trim().isEmpty()) ? "REPORT" : fileType.trim().toUpperCase();
        if (!ALLOWED_TYPES.contains(type)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不支持的文件类型: " + fileType);
        }

        MetaLookupApi.ModuleBrief module = metaLookupApi.module(moduleId);
        if (module == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "模块不存在");
        }

        String originName = file.getOriginalFilename();
        String ext = extOf(originName);
        validateFileType(file, ext);

        String[] sm3Out = new String[1];
        long[] sizeOut = new long[1];
        String relativePath;
        try (InputStream in = file.getInputStream()) {
            relativePath = storageService.save(in, ext, sm3Out, sizeOut);
        }

        LoginUser user = UserContext.get();
        FileMeta meta = new FileMeta();
        meta.setModuleId(moduleId);
        meta.setModuleCode(module.getModuleCode());
        meta.setPeriod(period == null || period.trim().isEmpty() ? null : period.trim());
        meta.setFileType(type);
        meta.setFileName(storageService.resolve(relativePath).getFileName().toString());
        meta.setOriginName(originName);
        meta.setFileFormat(ext);
        meta.setFilePath(relativePath);
        meta.setFileSize(sizeOut[0]);
        meta.setSm3(sm3Out[0]);
        meta.setStatus("UPLOADED");
        meta.setRemark(remark);
        meta.setDownloadCnt(0);
        meta.setUploadTime(LocalDateTime.now());
        if (user != null) {
            meta.setUploadBy(user.getUserId());
            meta.setUploadName(user.getRealName() == null ? user.getUsername() : user.getRealName());
        }
        meta.setCreateBy(user == null ? "SYSTEM" : user.getUsername());

        try {
            // 数据库提交成功才保留落盘文件：事务回滚或提交失败时补偿删除，避免产生孤儿文件
            transactionTemplate.executeWithoutResult(status -> fileMetaMapper.insert(meta));
        } catch (RuntimeException | Error ex) {
            storageService.delete(relativePath);
            log.warn("文件入库失败，已清理落盘文件 path={} err={}", relativePath, ex.getMessage());
            throw ex;
        }
        log.info("文件上传成功 module={} name={} size={} sm3={}", module.getModuleCode(), originName, sizeOut[0], sm3Out[0]);
        return toVO(meta, module.getModuleName(), sizeOut[0]);
    }

    @Override
    public PageResult<FileMetaVO> page(FileQuery query) {
        QueryWrapper<FileMeta> w = new QueryWrapper<>();
        // 文件上传页只展示人工上传的文件，生成的报文（PACKET）在报文页面单独展示
        w.ne("FILE_TYPE", "PACKET");
        if (notBlank(query.getModuleId())) {
            w.eq("MODULE_ID", query.getModuleId());
        }
        if (notBlank(query.getPeriod())) {
            w.eq("PERIOD", query.getPeriod());
        }
        if (notBlank(query.getFileType())) {
            w.eq("FILE_TYPE", query.getFileType());
        }
        if (notBlank(query.getKeyword())) {
            w.like("ORIGIN_NAME", query.getKeyword().trim());
        }
        w.orderByDesc("UPLOAD_TIME");

        int num = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int size = query.getPageSize() == null || query.getPageSize() < 1 ? 10 : query.getPageSize();
        Page<FileMeta> page = fileMetaMapper.selectPage(new Page<>(num, size), w);

        // 模块名批量取，避免逐行查库
        List<FileMeta> rows = page.getRecords();
        Map<String, String> moduleNames = moduleNames(rows);
        List<FileMetaVO> list = rows.stream()
                .map(m -> toVO(m, moduleNames.get(m.getModuleId()), m.getFileSize()))
                .collect(Collectors.toList());
        return new PageResult<>(list, page.getTotal(), page.getSize(), page.getCurrent());
    }

    @Override
    public FileMetaVO get(String id) {
        FileMeta meta = requireMeta(id);
        return toVO(meta, moduleName(meta.getModuleId()), meta.getFileSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Path resolveForDownload(String id) {
        FileMeta meta = requireMeta(id);
        // 越权防护：仅超管或文件上传人本人可下载，防止遍历文件 id 下载他人报送附件；
        // 系统生成的报文（PACKET）对该模块有权限的登录用户均可下载
        LoginUser user = UserContext.get();
        if (user == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        boolean packet = "PACKET".equalsIgnoreCase(meta.getFileType());
        if (!packet && !user.isSuperAdmin() && !Objects.equals(user.getUserId(), meta.getUploadBy())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权下载他人上传的文件");
        }
        Path path = storageService.resolve(meta.getFilePath());
        if (!path.toFile().exists()) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "文件实体已丢失，请联系管理员");
        }
        fileMetaMapper.increaseDownloadCnt(id);
        return path;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id, boolean removeEntity) {
        FileMeta meta = requireMeta(id);
        fileMetaMapper.deleteById(id);
        if (removeEntity) {
            final String filePath = meta.getFilePath();
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                // 事务提交成功后再删盘：避免回滚时文件已被删除导致记录指向不存在的文件
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        storageService.delete(filePath);
                    }
                });
            } else {
                storageService.delete(filePath);
            }
        }
        log.info("文件删除 id={} name={} 实体删除={}", id, meta.getOriginName(), removeEntity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileMetaVO verify(String id) throws IOException {
        FileMeta meta = requireMeta(id);
        if (!storageService.exists(meta.getFilePath())) {
            meta.setStatus("INVALID");
            meta.setRemark(appendRemark(meta.getRemark(), "文件实体不存在"));
            fileMetaMapper.updateById(meta);
            return toVO(meta, moduleName(meta.getModuleId()), meta.getFileSize());
        }
        String actual = storageService.calcSm3(meta.getFilePath());
        boolean same = actual != null && actual.equalsIgnoreCase(meta.getSm3());
        meta.setStatus(same ? "VERIFIED" : "INVALID");
        if (!same) {
            meta.setRemark(appendRemark(meta.getRemark(), "SM3 不一致，文件可能被篡改"));
        }
        fileMetaMapper.updateById(meta);
        log.info("文件校验 id={} 结果={}", id, meta.getStatus());
        return toVO(meta, moduleName(meta.getModuleId()), meta.getFileSize());
    }

    // ---------------- 内部辅助 ----------------

    private FileMeta requireMeta(String id) {
        if (id == null || id.trim().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "缺少文件 ID");
        }
        FileMeta meta = fileMetaMapper.selectById(id);
        if (meta == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "文件记录不存在");
        }
        return meta;
    }

    private Map<String, String> moduleNames(List<FileMeta> rows) {
        Set<String> ids = rows.stream().map(FileMeta::getModuleId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> map = new HashMap<>(ids.size());
        metaLookupApi.modules(new ArrayList<>(ids)).forEach((id, m) -> map.put(id, m.getModuleName()));
        return map;
    }

    private String moduleName(String moduleId) {
        if (moduleId == null) {
            return null;
        }
        MetaLookupApi.ModuleBrief m = metaLookupApi.module(moduleId);
        return m == null ? null : m.getModuleName();
    }

    private FileMetaVO toVO(FileMeta meta, String moduleName, Long size) {
        FileMetaVO vo = new FileMetaVO();
        vo.setId(meta.getId());
        vo.setModuleId(meta.getModuleId());
        vo.setModuleCode(meta.getModuleCode());
        vo.setModuleName(moduleName);
        vo.setPeriod(meta.getPeriod());
        vo.setFileType(meta.getFileType());
        vo.setOriginName(meta.getOriginName());
        vo.setFileFormat(meta.getFileFormat());
        vo.setFileSize(size == null ? 0L : size);
        vo.setSizeText(sizeText(size));
        vo.setSm3(meta.getSm3());
        vo.setStatus(meta.getStatus());
        vo.setRemark(meta.getRemark());
        vo.setUploadName(meta.getUploadName());
        vo.setUploadTime(meta.getUploadTime());
        vo.setDownloadCnt(meta.getDownloadCnt());
        return vo;
    }

    private String sizeText(Long bytes) {
        if (bytes == null || bytes <= 0) {
            return "0 B";
        }
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format("%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024) {
            return String.format("%.1f MB", mb);
        }
        return String.format("%.2f GB", mb / 1024.0);
    }

    private String appendRemark(String old, String add) {
        if (old == null || old.trim().isEmpty()) {
            return add;
        }
        String merged = old + "；" + add;
        return merged.length() > 480 ? merged.substring(0, 480) : merged;
    }

    private String extOf(String name) {
        if (name == null) {
            return "";
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        String ext = name.substring(dot + 1).toLowerCase();
        // 扩展名过长视为无扩展名，防止异常文件名撑爆字段
        return ext.length() > 15 ? "" : ext;
    }

    private static Set<String> mimes(String[] generic, String... extra) {
        Set<String> set = new HashSet<>(Arrays.asList(generic));
        set.addAll(Arrays.asList(extra));
        return Collections.unmodifiableSet(set);
    }

    /** 扩展名 + MIME + 文件头魔数三重白名单校验 */
    private void validateFileType(MultipartFile file, String ext) throws IOException {
        if (ext.isEmpty() || !ALLOWED_EXTS.contains(ext)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不支持的文件格式，仅支持 xls/xlsx/csv/pdf/xml/zip");
        }
        String ct = file.getContentType();
        String mime = ct == null ? "" : ct.split(";")[0].trim().toLowerCase();
        if (!ALLOWED_MIMES.get(ext).contains(mime)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "文件类型与扩展名不匹配");
        }
        try (InputStream in = file.getInputStream()) {
            if (!magicMatches(ext, in)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "文件内容与扩展名不匹配");
            }
        }
    }

    private boolean magicMatches(String ext, InputStream in) throws IOException {
        byte[] head = new byte[64 * 1024];
        int n = 0;
        int r;
        while (n < head.length && (r = in.read(head, n, head.length - n)) > 0) {
            n += r;
        }
        if (n == 0) {
            return false;
        }
        switch (ext) {
            case "xls":
                return n >= 8 && startsWith(head, n, 0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1);
            case "xlsx":
                return n >= 4 && startsWith(head, n, 0x50, 0x4B, 0x03, 0x04);
            case "zip":
                return n >= 4 && (startsWith(head, n, 0x50, 0x4B, 0x03, 0x04)
                        || startsWith(head, n, 0x50, 0x4B, 0x05, 0x06)
                        || startsWith(head, n, 0x50, 0x4B, 0x07, 0x08));
            case "pdf":
                return n >= 5 && head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F' && head[4] == '-';
            case "xml":
                return looksLikeText(head, n) && startsWithXml(head, n);
            case "csv":
                return looksLikeText(head, n);
            default:
                return false;
        }
    }

    private boolean startsWith(byte[] buf, int len, int... magic) {
        if (len < magic.length) {
            return false;
        }
        for (int i = 0; i < magic.length; i++) {
            if ((buf[i] & 0xFF) != magic[i]) {
                return false;
            }
        }
        return true;
    }

    /** 纯文本判定：不含 NUL 及除 \t \r \n 外的控制字符 */
    private boolean looksLikeText(byte[] buf, int len) {
        for (int i = 0; i < len; i++) {
            int b = buf[i] & 0xFF;
            if (b == 0) {
                return false;
            }
            if (b < 0x20 && b != '\t' && b != '\n' && b != '\r') {
                return false;
            }
        }
        return true;
    }

    private boolean startsWithXml(byte[] buf, int len) {
        int i = 0;
        if (len >= 3 && (buf[0] & 0xFF) == 0xEF && (buf[1] & 0xFF) == 0xBB && (buf[2] & 0xFF) == 0xBF) {
            i = 3;
        }
        while (i < len && (buf[i] == ' ' || buf[i] == '\t' || buf[i] == '\r' || buf[i] == '\n')) {
            i++;
        }
        return i < len && buf[i] == '<';
    }

    private boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
