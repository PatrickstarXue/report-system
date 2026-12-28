package com.bank.report.sys.service.impl;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.UserContext;
import com.bank.report.sys.service.UpstreamDictService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.RichTextString;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.model.SharedStrings;
import org.apache.poi.xssf.model.StylesTable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** 上游系统字典实现。 */
@Service
public class UpstreamDictServiceImpl implements UpstreamDictService {

    private static final Logger log = LoggerFactory.getLogger(UpstreamDictServiceImpl.class);
    private static final DataFormatter FORMATTER = new DataFormatter();

    /** 上传 zip 总大小上限 */
    private static final long MAX_ZIP_BYTES = 50L * 1024 * 1024;
    /** 单个 Excel 文件大小上限 */
    private static final long MAX_EXCEL_BYTES = 30L * 1024 * 1024;
    /** zip 单个条目解压后大小上限 */
    private static final long MAX_ENTRY_BYTES = 20L * 1024 * 1024;
    /** zip 全部条目解压总量上限 */
    private static final long MAX_TOTAL_UNCOMPRESSED = 100L * 1024 * 1024;
    /** zip 条目数上限（含目录） */
    private static final int MAX_ZIP_ENTRIES = 200;
    /** 单文件工作表数量上限 */
    private static final int MAX_SHEETS = 50;
    /** 单文件总行数上限 */
    private static final int MAX_TOTAL_ROWS = 100_000;
    /** 单行列数上限 */
    private static final int MAX_COLUMNS = 200;
    /** 单元格文本最大长度（Excel 单元格上限） */
    private static final int MAX_CELL_LEN = 32767;
    /** 批量入库大小 */
    private static final int BATCH_SIZE = 2000;
    /** 压缩比上限（解压后 / 压缩后），仅对超过 1MB 的条目生效 */
    private static final long MAX_COMPRESSION_RATIO = 100;
    private static final String INSERT_ROW_SQL =
            "INSERT INTO SYS_UPSTREAM_DICT_ROW (ID, FILE_ID, SYS_NAME, SHEET_NAME, ROW_NO, ROW_DATA, CREATE_TIME, DELETED)"
                    + " VALUES (?,?,?,?,?,?,?,0)";

    @Value("${report.dict.upload-root:./data/upstream-dict}")
    private String uploadRoot;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadSingle(MultipartFile file, String sysName) {
        checkExcelFile(file);
        String name = StringUtils.hasText(sysName) ? sysName.trim() : stripExt(file.getOriginalFilename());
        return saveOne(file, name);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<Map<String, Object>> uploadZip(MultipartFile zip) {
        if (zip == null || zip.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择要上传的 zip 文件");
        }
        if (zip.getSize() > MAX_ZIP_BYTES) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "压缩包超过 " + (MAX_ZIP_BYTES / 1024 / 1024) + "MB 上限");
        }
        List<Map<String, Object>> results = new ArrayList<>();
        Path tmp = null;
        try {
            tmp = Files.createTempFile("upstream-dict-", ".zip");
            zip.transferTo(tmp.toFile());
            if (Files.size(tmp) > MAX_ZIP_BYTES) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "压缩包超过 " + (MAX_ZIP_BYTES / 1024 / 1024) + "MB 上限");
            }
            // ZipFile 可读取中央目录里的准确压缩/解压大小，便于做压缩比与总量校验
            try (ZipFile zf = openZip(tmp.toFile())) {
                Enumeration<? extends ZipEntry> entries = zf.entries();
                int entryCount = 0;
                long totalUncompressed = 0;
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (++entryCount > MAX_ZIP_ENTRIES) {
                        throw new BusinessException(ResultCode.PARAM_ERROR, "压缩包条目数超过上限 " + MAX_ZIP_ENTRIES);
                    }
                    if (entry.isDirectory()) {
                        continue;
                    }
                    String fileName = new File(entry.getName()).getName();
                    if (!isExcel(fileName) || fileName.startsWith("~$")) {
                        continue;
                    }
                    long usize = entry.getSize();
                    long csize = entry.getCompressedSize();
                    if (usize > MAX_ENTRY_BYTES) {
                        throw new BusinessException(ResultCode.PARAM_ERROR, "条目解压后超过 "
                                + (MAX_ENTRY_BYTES / 1024 / 1024) + "MB：" + fileName);
                    }
                    if (csize > 0 && usize > 1024 * 1024 && usize / csize > MAX_COMPRESSION_RATIO) {
                        throw new BusinessException(ResultCode.PARAM_ERROR, "条目压缩比异常：" + fileName);
                    }
                    if (totalUncompressed + Math.max(usize, 0) > MAX_TOTAL_UNCOMPRESSED) {
                        throw new BusinessException(ResultCode.PARAM_ERROR, "压缩包解压总量超过上限");
                    }
                    byte[] bytes;
                    try (InputStream in = zf.getInputStream(entry)) {
                        bytes = readBounded(in, MAX_ENTRY_BYTES, fileName);
                    }
                    totalUncompressed += bytes.length;
                    if (totalUncompressed > MAX_TOTAL_UNCOMPRESSED) {
                        throw new BusinessException(ResultCode.PARAM_ERROR, "压缩包解压总量超过上限");
                    }
                    String sysName = stripExt(fileName);
                    results.add(saveOne(new ByteArrayMultipartFile(fileName, bytes), sysName));
                }
            }
        } catch (Exception e) {
            throw translateParseError("解析zip失败：", e);
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // 临时文件清理失败不影响主流程
                }
            }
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

    private static RuntimeException translateParseError(String prefix, Exception e) {
        Throwable t = e;
        while (t != null) {
            if (t instanceof BusinessException) {
                return (BusinessException) t;
            }
            t = t.getCause();
        }
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return new BusinessException(ResultCode.PARAM_ERROR, prefix + msg);
    }

    private void checkExcelFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择要上传的文件");
        }
        if (file.getSize() > MAX_EXCEL_BYTES) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "Excel 文件超过 " + (MAX_EXCEL_BYTES / 1024 / 1024) + "MB 上限");
        }
        String name = file.getOriginalFilename();
        String n = name == null ? "" : new File(name).getName().toLowerCase();
        if (!n.endsWith(".xls") && !n.endsWith(".xlsx")) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "仅支持 xls / xlsx 文件");
        }
    }

    private Map<String, Object> saveOne(MultipartFile file, String sysName) {
        checkExcelFile(file);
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
        int[] rowCount = new int[1];
        try (InputStream in = file.getInputStream()) {
            jdbcTemplate.update("UPDATE SYS_UPSTREAM_DICT_ROW SET DELETED = 1 WHERE SYS_NAME = ?", sysName);
            jdbcTemplate.update("UPDATE SYS_UPSTREAM_DICT_FILE SET DELETED = 1 WHERE SYS_NAME = ?", sysName);
            String lower = fileName.toLowerCase();
            if (lower.endsWith(".xlsx")) {
                parseXlsx(in, id, sysName, sheetNames, rowCount);
            } else {
                parseXls(in, id, sysName, sheetNames, rowCount);
            }
        } catch (Exception e) {
            throw translateParseError("解析Excel失败：", e);
        }

        String sheetJson;
        try { sheetJson = mapper.writeValueAsString(sheetNames); }
        catch (Exception e) { sheetJson = "[]"; }
        jdbcTemplate.update(
                "INSERT INTO SYS_UPSTREAM_DICT_FILE (ID, SYS_NAME, FILE_NAME, FILE_PATH, SHEETS, SHEET_COUNT,"
                        + " ROW_COUNT, UPLOAD_BATCH, CREATE_BY, CREATE_TIME, DELETED)"
                        + " VALUES (?,?,?,?,?,?,?,?,?,?,0)",
                id, sysName, fileName, filePath, sheetJson, sheetNames.size(), rowCount[0], batch, currentUser(),
                Timestamp.valueOf(LocalDateTime.now()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("sysName", sysName);
        result.put("fileName", fileName);
        result.put("sheetCount", sheetNames.size());
        result.put("rowCount", rowCount[0]);
        return result;
    }

    /** xlsx：SAX 事件模式流式解析工作表，按批入库 */
    private void parseXlsx(InputStream in, String fileId, String sysName,
                           List<String> sheetNames, int[] rowCount) throws Exception {
        try (OPCPackage pkg = OPCPackage.open(in)) {
            XSSFReader reader = new XSSFReader(pkg);
            SharedStrings sst = reader.getSharedStringsTable();
            StylesTable styles = reader.getStylesTable();
            XSSFReader.SheetIterator it = (XSSFReader.SheetIterator) reader.getSheetsData();
            int sheetTotal = 0;
            while (it.hasNext()) {
                if (++sheetTotal > MAX_SHEETS) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "Excel 工作表数量超过上限 " + MAX_SHEETS);
                }
                try (InputStream sheetIn = it.next()) {
                    String sheetName = it.getSheetName();
                    sheetNames.add(sheetName);
                    XMLReader xml = XMLHelper.newXMLReader();
                    SheetSaxHandler handler = new SheetSaxHandler(fileId, sysName, sheetName, sst, styles, rowCount);
                    xml.setContentHandler(handler);
                    xml.parse(new InputSource(sheetIn));
                    handler.flush();
                }
            }
        }
    }

    /** xls：受大小/行数上限约束的解析，按批入库（HSSF 最大 65536 行，文件已限 30MB） */
    private void parseXls(InputStream in, String fileId, String sysName,
                          List<String> sheetNames, int[] rowCount) throws Exception {
        try (Workbook wb = WorkbookFactory.create(in)) {
            int sheetTotal = wb.getNumberOfSheets();
            if (sheetTotal > MAX_SHEETS) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "Excel 工作表数量超过上限 " + MAX_SHEETS);
            }
            for (int s = 0; s < sheetTotal; s++) {
                Sheet sheet = wb.getSheetAt(s);
                String sheetName = sheet.getSheetName();
                sheetNames.add(sheetName);
                List<Object[]> batch = new ArrayList<>();
                int rn = 0;
                for (Row row : sheet) {
                    rn++;
                    rowCount[0]++;
                    if (rowCount[0] > MAX_TOTAL_ROWS) {
                        throw new BusinessException(ResultCode.PARAM_ERROR, "Excel 总行数超过上限 " + MAX_TOTAL_ROWS);
                    }
                    List<String> cells = new ArrayList<>();
                    int max = Math.min(row.getLastCellNum(), MAX_COLUMNS);
                    for (int c = 0; c < max; c++) {
                        Cell cell = row.getCell(c);
                        cells.add(truncate(cell == null ? "" : cellValue(cell)));
                    }
                    batch.add(newRowArgs(fileId, sysName, sheetName, rn, cells));
                    if (batch.size() >= BATCH_SIZE) {
                        flushRows(batch);
                    }
                }
                flushRows(batch);
            }
        }
    }

    private Object[] newRowArgs(String fileId, String sysName, String sheetName, int rowNo, List<String> cells) {
        String json;
        try {
            json = mapper.writeValueAsString(cells);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "序列化行数据失败");
        }
        return new Object[]{
                UUID.randomUUID().toString().replace("-", ""), fileId, sysName, sheetName, rowNo, json,
                Timestamp.valueOf(LocalDateTime.now())
        };
    }

    private void flushRows(List<Object[]> batch) {
        if (batch.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(INSERT_ROW_SQL, batch);
        batch.clear();
    }

    private String truncate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > MAX_CELL_LEN ? s.substring(0, MAX_CELL_LEN) : s;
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

    /** 兼容 Windows 压缩工具的 GBK 条目名：先按 UTF-8 遍历条目名，失败回退 GBK */
    private ZipFile openZip(File file) throws IOException {
        ZipFile utf8 = null;
        try {
            utf8 = new ZipFile(file, StandardCharsets.UTF_8);
            Enumeration<? extends ZipEntry> en = utf8.entries();
            while (en.hasMoreElements()) {
                en.nextElement();
            }
            return utf8;
        } catch (Exception e) {
            if (utf8 != null) {
                try {
                    utf8.close();
                } catch (IOException ignored) {
                    // ignore
                }
            }
            return new ZipFile(file, Charset.forName("GBK"));
        }
    }

    private byte[] readBounded(InputStream in, long maxBytes, String name) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0;
        int len;
        while ((len = in.read(buf)) > 0) {
            total += len;
            if (total > maxBytes) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "条目解压后超过大小上限：" + name);
            }
            out.write(buf, 0, len);
        }
        return out.toByteArray();
    }

    private String currentUser() {
        try {
            return UserContext.get() == null ? "system" : UserContext.get().getUsername();
        } catch (Exception e) {
            return "system";
        }
    }

    /** xlsx 工作表 SAX 事件处理器：边解析边批量入库，不构建整表 DOM */
    private final class SheetSaxHandler extends DefaultHandler {
        private final String fileId;
        private final String sysName;
        private final String sheetName;
        private final SharedStrings sst;
        private final StylesTable styles;
        private final DataFormatter formatter = new DataFormatter();
        private final int[] rowCount;
        private final List<Object[]> batch = new ArrayList<>();

        private int rn;
        private boolean inCell;
        private boolean inFormula;
        private int col;
        private int nextCol;
        private String cellType;
        private int styleIdx;
        private StringBuilder valueBuf;
        private List<String> cells;

        SheetSaxHandler(String fileId, String sysName, String sheetName, SharedStrings sst,
                        StylesTable styles, int[] rowCount) {
            this.fileId = fileId;
            this.sysName = sysName;
            this.sheetName = sheetName;
            this.sst = sst;
            this.styles = styles;
            this.rowCount = rowCount;
        }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attrs) {
            String tag = tag(localName, qName);
            if ("row".equals(tag)) {
                cells = new ArrayList<>();
                nextCol = 0;
            } else if ("c".equals(tag)) {
                inCell = true;
                inFormula = false;
                cellType = attrs.getValue("t");
                styleIdx = parseInt(attrs.getValue("s"), 0);
                col = colIndex(attrs.getValue("r"));
                if (col < 0) {
                    col = nextCol;
                }
                nextCol = col + 1;
                valueBuf = new StringBuilder();
            } else if ("f".equals(tag)) {
                inFormula = true;
            }
        }

        @Override
        public void characters(char[] ch, int start, int length) {
            if (inCell && !inFormula) {
                int remain = MAX_CELL_LEN - valueBuf.length();
                if (remain > 0) {
                    valueBuf.append(ch, start, Math.min(length, remain));
                }
            }
        }

        @Override
        public void endElement(String uri, String localName, String qName) {
            String tag = tag(localName, qName);
            if ("f".equals(tag)) {
                inFormula = false;
            } else if ("c".equals(tag)) {
                if (inCell) {
                    if (cells == null) {
                        cells = new ArrayList<>();
                    }
                    if (col >= 0 && col < MAX_COLUMNS) {
                        while (cells.size() <= col) {
                            cells.add("");
                        }
                        cells.set(col, truncate(cellText(cellType, valueBuf.toString())));
                    }
                }
                inCell = false;
                valueBuf = null;
            } else if ("row".equals(tag)) {
                emitRow(cells == null ? Collections.<String>emptyList() : cells);
                cells = null;
            }
        }

        void flush() {
            flushRows(batch);
        }

        private void emitRow(List<String> rowCells) {
            rn++;
            rowCount[0]++;
            if (rowCount[0] > MAX_TOTAL_ROWS) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "Excel 总行数超过上限 " + MAX_TOTAL_ROWS);
            }
            batch.add(newRowArgs(fileId, sysName, sheetName, rn, rowCells));
            if (batch.size() >= BATCH_SIZE) {
                flushRows(batch);
            }
        }

        private String cellText(String t, String raw) {
            if (t == null || "n".equals(t)) {
                if (raw.isEmpty()) {
                    return "";
                }
                try {
                    double d = Double.parseDouble(raw);
                    String fmt = "General";
                    if (styles != null && styleIdx >= 0 && styleIdx < styles.getNumCellStyles()) {
                        String f = styles.getStyleAt(styleIdx).getDataFormatString();
                        if (f != null && !f.isEmpty()) {
                            fmt = f;
                        }
                    }
                    return formatter.formatRawCellContents(d, styleIdx, fmt, false);
                } catch (NumberFormatException e) {
                    return raw;
                }
            }
            switch (t) {
                case "s": {
                    try {
                        int idx = Integer.parseInt(raw.trim());
                        if (sst != null && idx >= 0 && idx < sst.getUniqueCount()) {
                            RichTextString item = sst.getItemAt(idx);
                            return item == null ? "" : item.getString();
                        }
                    } catch (NumberFormatException ignored) {
                        // 无效索引按空串处理
                    }
                    return "";
                }
                case "b":
                    return "1".equals(raw) ? "TRUE" : "FALSE";
                case "inlineStr":
                case "str":
                case "e":
                case "d":
                default:
                    return raw;
            }
        }
    }

    private static String tag(String localName, String qName) {
        return localName != null && !localName.isEmpty() ? localName : qName;
    }

    private static int parseInt(String s, int def) {
        if (s == null || s.isEmpty()) {
            return def;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** 列引用（如 AB12）转 0 基列号 */
    private static int colIndex(String ref) {
        if (ref == null || ref.isEmpty()) {
            return -1;
        }
        int idx = 0;
        int letters = 0;
        for (int i = 0; i < ref.length(); i++) {
            char c = ref.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                idx = idx * 26 + (c - 'A' + 1);
                letters++;
            } else if (c >= 'a' && c <= 'z') {
                idx = idx * 26 + (c - 'a' + 1);
                letters++;
            } else {
                break;
            }
            if (letters > 3) {
                return -1;
            }
        }
        return letters == 0 ? -1 : idx - 1;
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
        public InputStream getInputStream() { return new ByteArrayInputStream(bytes); }
        public void transferTo(File dest) throws IOException {
            Files.write(dest.toPath(), bytes);
        }
    }
}
