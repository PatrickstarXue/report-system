package com.bank.report.system.file.service;

import cn.hutool.crypto.SmUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 文件实体存储：本地磁盘目录 + SM3 摘要。
 * <p>
 * 目录结构：{root}/{yyyy}/{MM}/{uuid}.{ext}
 * 库内只存相对路径，换根目录不影响历史记录。
 * <p>
 * SM3 采用流式分块计算，避免大文件全量读入内存。
 */
@Slf4j
@Service
public class FileStorageService {

    @Value("${report.file.root:./data/files}")
    private String root;

    @PostConstruct
    public void init() throws IOException {
        Path p = rootPath();
        if (!Files.exists(p)) {
            Files.createDirectories(p);
            log.info("文件存储根目录已创建: {}", p.toAbsolutePath());
        }
    }

    public Path rootPath() {
        return Paths.get(root).toAbsolutePath().normalize();
    }

    /**
     * 保存文件并返回相对路径。
     * <p>
     * 先落盘、再从盘上流式计算 SM3 —— 这样不必在内存里同时持有
     * 输入流与摘要上下文，也避免把整个文件读进堆。
     *
     * @param in      输入流，由调用方负责关闭
     * @param ext     扩展名（小写，不带点），可为空
     * @param sm3Out  输出参数：用于回传计算出的 SM3，长度 1
     * @param sizeOut 输出参数：用于回传字节数，长度 1
     */
    public String save(InputStream in, String ext, String[] sm3Out, long[] sizeOut) throws IOException {
        LocalDate today = LocalDate.now();
        String relative = today.format(DateTimeFormatter.ofPattern("yyyy/MM"));
        Path dir = rootPath().resolve(relative);
        Files.createDirectories(dir);

        // 落盘扩展名仅保留字母数字并限制长度，避免异常扩展名进入存储目录
        String safeExt = ext == null ? "" : ext.toLowerCase().replaceAll("[^a-z0-9]", "");
        if (safeExt.length() > 10) {
            safeExt = "";
        }
        String storedName = java.util.UUID.randomUUID().toString().replace("-", "")
                + (safeExt.isEmpty() ? "" : "." + safeExt);
        Path target = dir.resolve(storedName);

        long total = 0;
        try {
            total = Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // 写失败时清理半截文件，避免留垃圾
            Files.deleteIfExists(target);
            throw e;
        }

        sm3Out[0] = calcSm3(relative + "/" + storedName);
        sizeOut[0] = total;
        return relative + "/" + storedName;
    }

    /** 按相对路径解析出绝对路径，越界（如 ../）直接拒绝 */
    public Path resolve(String relativePath) {
        if (relativePath == null || relativePath.trim().isEmpty()) {
            throw new IllegalArgumentException("文件路径为空");
        }
        Path root = rootPath();
        Path target = root.resolve(relativePath).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("非法文件路径: " + relativePath);
        }
        return target;
    }

    public boolean exists(String relativePath) {
        try {
            return Files.exists(resolve(relativePath));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** 重新计算 SM3，用于完整性校验 */
    public String calcSm3(String relativePath) throws IOException {
        try (InputStream in = Files.newInputStream(resolve(relativePath))) {
            return SmUtil.sm3().digestHex(in);
        }
    }

    /** 删除实体文件，文件已不存在时静默返回 */
    public boolean delete(String relativePath) {
        try {
            return Files.deleteIfExists(resolve(relativePath));
        } catch (IOException | IllegalArgumentException e) {
            log.warn("删除文件失败 path={} err={}", relativePath, e.getMessage());
            return false;
        }
    }
}
