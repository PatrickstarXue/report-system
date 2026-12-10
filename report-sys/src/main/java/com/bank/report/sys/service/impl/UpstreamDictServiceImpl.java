package com.bank.report.sys.service.impl;

import com.bank.report.common.security.UserContext;
import com.bank.report.sys.service.UpstreamDictService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 上游系统字典实现。 */
@Service
public class UpstreamDictServiceImpl implements UpstreamDictService {

    private static final Logger log = LoggerFactory.getLogger(UpstreamDictServiceImpl.class);
    private static final DataFormatter FORMATTER = new DataFormatter();

    @Value("${report.dict.upload-root:./data/upstream-dict}")
    private String uploadRoot;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public Map<String, Object> uploadSingle(MultipartFile file, String sysName) {
        String name = StringUtils.hasText(sysName) ? sysName.trim() : stripExt(file.getOriginalFilename());
        return saveOne(file, name);
    }

    @Override
    @Transactional
    public List<Map<String, Object>> uploadZip(MultipartFile zip) {
        List<Map<String, Object>> results = new ArrayList<>();
        try {
            byte[] zipBytes = readAll(zip.getInputStream());
            // Windows 压缩工具常用 GBK 编码条目名，Java 默认 UTF-8 会抛 MALFORMED，先探测再解析。
            Charset charset = detectZipCharset(zipBytes);
            log.info("上传zip编码探测结果={} 条目字节数={}", charset.name(), zipBytes.length);
            try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), charset)) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    String fileName = new File(entry.getName()).getName();
                    if (!isExcel(fileName) || fileName.startsWith("~$")) continue;
                    String sysName = stripExt(fileName);
                    byte[] bytes = readAll(zis);
                    results.add(saveOne(new ByteArrayMultipartFile(fileName, bytes), sysName));
                    zis.closeEntry();
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("解析zip失败：" + e.getMessage(), e);
        }
        return results;
    }

    @Override
    public List<String> systems() {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT SYS_NAME FROM SYS_UPSTREAM_DICT_FILE WHERE DELETED = 0 ORDER BY SYS_NAME",
                String.class);
    }

    @Override
    public List<Map<String, Object>> files(String sysName) {
        StringBuilder sql = new StringBuilder("SELECT ID, SYS_NAME, FILE_NAME, SHEET_COUNT, ROW_COUNT, CREATE_TIME"
                + " FROM SYS_UPSTREAM_DICT_FILE WHERE DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(sysName)) { sql.append(" AND SYS_NAME = ? "); args.add(sysName); }
        sql.append(" ORDER BY CREATE_TIME DESC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", rs.getString("ID"));
            m.put("sysName", rs.getString("SYS_NAME"));
            m.put("fileName", rs.getString("FILE_NAME"));
            m.put("sheetCount", rs.getInt("SHEET_COUNT"));
            m.put("rowCount", rs.getInt("ROW_COUNT"));
            Timestamp t = rs.getTimestamp("CREATE_TIME");
            m.put("createTime", t == null ? null : t.toLocalDateTime().toString());
            return m;
        }, args.toArray());
    }

    @Override
    public List<Map<String, Object>> sheets(String fileId) {
        List<String> fs = jdbcTemplate.query(
                "SELECT SHEETS FROM SYS_UPSTREAM_DICT_FILE WHERE ID = ? AND DELETED = 0",
                (rs, i) -> rs.getString("SHEETS"), fileId);
        List<Map<String, Object>> result = new ArrayList<>();
        if (fs.isEmpty()) return result;
        Object sheetsObj = fs.get(0);
        try {
            List<String> names = mapper.readValue(sheetsObj == null ? "[]" : String.valueOf(sheetsObj), List.class);
            for (String n : names) {
                Long cnt = jdbcTemplate.queryForObject(
                        "SELECT COUNT(1) FROM SYS_UPSTREAM_DICT_ROW WHERE FILE_ID = ? AND SHEET_NAME = ? AND DELETED = 0",
                        Long.class, fileId, n);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("sheetName", n);
                m.put("rowCount", cnt == null ? 0 : cnt);
                result.add(m);
            }
        } catch (Exception e) {
            log.warn("解析sheet列表失败 fileId={}", fileId, e);
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> rows(String fileId, String sheetName, Integer limit) {
        int lim = limit == null || limit < 1 ? 500 : Math.min(limit, 5000);
        StringBuilder sql = new StringBuilder("SELECT ROW_NO, ROW_DATA FROM SYS_UPSTREAM_DICT_ROW"
                + " WHERE FILE_ID = ? AND DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        args.add(fileId);
        if (StringUtils.hasText(sheetName)) { sql.append(" AND SHEET_NAME = ? "); args.add(sheetName); }
        sql.append(" ORDER BY ROW_NO LIMIT ?");
        args.add(lim);
        return jdbcTemplate.query(sql.toString(), (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("rowNo", rs.getInt("ROW_NO"));
            String json = rs.getString("ROW_DATA");
            try {
                m.put("cells", mapper.readValue(json == null ? "[]" : json, List.class));
            } catch (Exception e) {
                m.put("cells", new ArrayList<>());
            }
            return m;
        }, args.toArray());
    }

    @Override
    public void delete(String fileId) {
        jdbcTemplate.update("UPDATE SYS_UPSTREAM_DICT_FILE SET DELETED = 1 WHERE ID = ?", fileId);
        jdbcTemplate.update("UPDATE SYS_UPSTREAM_DICT_ROW SET DELETED = 1 WHERE FILE_ID = ?", fileId);
    }

    // ---------------- internal ----------------

    private Map<String, Object> saveOne(MultipartFile file, String sysName) {
        String id = UUID.randomUUID().toString().replace("-", "");
        String batch = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String fileName = file.getOriginalFilename() == null ? "unknown.xls" : file.getOriginalFilename();
        String filePath = "";
        try {
            Path dir = Paths.get(uploadRoot);
            Files.createDirectories(dir);
            Path target = dir.resolve(id + "_" + new File(fileName).getName());
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            filePath = target.toAbsolutePath().toString();
        } catch (Exception e) {
            log.warn("保存文件失败，仍继续解析入库 fileName={}", fileName, e);
        }

        List<String> sheetNames = new ArrayList<>();
        int rowCount = 0;
        try (InputStream in = file.getInputStream(); Workbook wb = WorkbookFactory.create(in)) {
            jdbcTemplate.update("UPDATE SYS_UPSTREAM_DICT_ROW SET DELETED = 1 WHERE SYS_NAME = ?", sysName);
            jdbcTemplate.update("UPDATE SYS_UPSTREAM_DICT_FILE SET DELETED = 1 WHERE SYS_NAME = ?", sysName);
            for (int s = 0; s < wb.getNumberOfSheets(); s++) {
                Sheet sheet = wb.getSheetAt(s);
                String sheetName = sheet.getSheetName();
                sheetNames.add(sheetName);
                List<Object[]> rowsToInsert = new ArrayList<>();
                int rn = 0;
                for (Row row : sheet) {
                    rn++;
                    List<String> cells = new ArrayList<>();
                    int max = row.getLastCellNum() < 0 ? 0 : row.getLastCellNum();
                    for (int c = 0; c < max; c++) {
                        Cell cell = row.getCell(c);
                        cells.add(cell == null ? "" : cellValue(cell));
                    }
                    String json = mapper.writeValueAsString(cells);
                    rowsToInsert.add(new Object[]{
                            UUID.randomUUID().toString().replace("-", ""), id, sysName, sheetName, rn, json,
                            Timestamp.valueOf(LocalDateTime.now())
                    });
                }
                if (!rowsToInsert.isEmpty()) {
                    jdbcTemplate.batchUpdate(
                            "INSERT INTO SYS_UPSTREAM_DICT_ROW (ID, FILE_ID, SYS_NAME, SHEET_NAME, ROW_NO, ROW_DATA, CREATE_TIME, DELETED)"
                                    + " VALUES (?,?,?,?,?,?,?,0)", rowsToInsert);
                    rowCount += rowsToInsert.size();
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("解析Excel失败：" + fileName, e);
        }

        String sheetJson;
        try { sheetJson = mapper.writeValueAsString(sheetNames); }
        catch (Exception e) { sheetJson = "[]"; }
        jdbcTemplate.update(
                "INSERT INTO SYS_UPSTREAM_DICT_FILE (ID, SYS_NAME, FILE_NAME, FILE_PATH, SHEETS, SHEET_COUNT,"
                        + " ROW_COUNT, UPLOAD_BATCH, CREATE_BY, CREATE_TIME, DELETED)"
                        + " VALUES (?,?,?,?,?,?,?,?,?,?,0)",
                id, sysName, fileName, filePath, sheetJson, sheetNames.size(), rowCount, batch, currentUser(),
                Timestamp.valueOf(LocalDateTime.now()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("sysName", sysName);
        result.put("fileName", fileName);
        result.put("sheetCount", sheetNames.size());
        result.put("rowCount", rowCount);
        return result;
    }

    private String cellValue(Cell cell) {
        if (cell.getCellType() == CellType.FORMULA) {
            return FORMATTER.formatCellValue(cell);
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                return FORMATTER.formatCellValue(cell);
            }
            double v = cell.getNumericCellValue();
            if (v == Math.rint(v)) return String.valueOf((long) v);
            return String.valueOf(v);
        }
        return FORMATTER.formatCellValue(cell);
    }

    private boolean isExcel(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".xls") || n.endsWith(".xlsx");
    }

    private String stripExt(String name) {
        if (name == null) return "未命名系统";
        String n = new File(name).getName();
        int i = n.lastIndexOf('.');
        return i > 0 ? n.substring(0, i) : n;
    }

    private Charset detectZipCharset(byte[] zipBytes) {
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                // 仅遍历条目名，触发 UTF-8 解码校验
            }
            return StandardCharsets.UTF_8;
        } catch (Exception e) {
            return Charset.forName("GBK");
        }
    }

    private byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int len;
        while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
        return out.toByteArray();
    }

    private String currentUser() {
        try {
            return UserContext.get() == null ? "system" : UserContext.get().getUsername();
        } catch (Exception e) {
            return "system";
        }
    }

    /** 轻量 MultipartFile 实现，用于 zip 内条目转交 saveOne，不依赖 spring-test。 */
    private static class ByteArrayMultipartFile implements MultipartFile {
        private final String name;
        private final byte[] bytes;

        ByteArrayMultipartFile(String name, byte[] bytes) {
            this.name = name;
            this.bytes = bytes;
        }

        public String getName() { return "file"; }
        public String getOriginalFilename() { return name; }
        public String getContentType() { return "application/octet-stream"; }
        public boolean isEmpty() { return bytes == null || bytes.length == 0; }
        public long getSize() { return bytes == null ? 0 : bytes.length; }
        public byte[] getBytes() { return bytes; }
        public InputStream getInputStream() { return new java.io.ByteArrayInputStream(bytes); }
        public void transferTo(File dest) throws java.io.IOException {
            Files.write(dest.toPath(), bytes);
        }
    }
}
