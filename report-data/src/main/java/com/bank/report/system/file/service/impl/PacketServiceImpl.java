package com.bank.report.system.file.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.file.dto.PacketBatchDownloadRequest;
import com.bank.report.system.file.dto.PacketGenerateRequest;
import com.bank.report.system.file.dto.PacketGenerateResult;
import com.bank.report.system.file.dto.PacketQuery;
import com.bank.report.system.file.dto.PacketRowVO;
import com.bank.report.system.file.entity.FileMeta;
import com.bank.report.system.file.mapper.FileMetaMapper;
import com.bank.report.system.file.service.FileStorageService;
import com.bank.report.system.file.service.PacketFormat;
import com.bank.report.system.file.service.PacketService;
import com.bank.report.system.metadata.util.TableNaming;
import com.bank.report.system.report.util.ReportPeriod;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 报送报文：按期次汇总模块下各报表数据，输出对应监管格式的报文文件。
 * <p>
 * 解锁条件：该模块该期次的报送事项流程（SYS_WF_INSTANCE，BIZ_TYPE=REPORT_GENERATION）
 * 全部审批通过（APPROVED），且至少存在一条流程记录；驳回或审批中均视为未解锁。
 */
@Slf4j
@Service
public class PacketServiceImpl implements PacketService {

    private static final String FILE_TYPE_PACKET = "PACKET";
    private static final String STATUS_GENERATED = "GENERATED";
    private static final String STATUS_READY = "READY";
    private static final String STATUS_LOCKED = "LOCKED";
    private static final Charset GB18030 = Charset.forName("GB18030");
    private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,62}$");
    /** 同实例内报文入库串行化，跨实例由唯一索引 UK_FILE_PACKET 兜底 */
    private static final Object PACKET_SAVE_LOCK = new Object();
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String[] ORG_FIELDS = {"ORG_CODE", "OBJCODE", "ISSUER_CODE", "TAX_ORG_CODE", "BANK_CODE"};

    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private FileMetaMapper fileMetaMapper;
    @Autowired private FileStorageService storageService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired
    @Qualifier("gbaseJdbcTemplate")
    private JdbcTemplate gbaseJdbcTemplate;

    @Override
    public PageResult<PacketRowVO> page(PacketQuery query) {
        if (query == null || !StringUtils.hasText(query.getModuleId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请先从总地图选择报送模块");
        }
        MetaLookupApi.ModuleBrief module = metaLookupApi.module(query.getModuleId());
        if (module == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "模块不存在");
        }
        PacketFormat format = PacketFormat.of(module.getModuleCode());
        ModuleState state = buildState(module.getId());
        Map<String, FileMeta> packets = packetByPeriod(module.getId());

        String periodFilter = trimToNull(query.getPeriod());
        if (periodFilter != null) {
            try {
                periodFilter = ReportPeriod.normalizePeriod(periodFilter);
            } catch (Exception ignore) {
                // 保留原始输入，匹配不到即空列表
            }
        }
        String statusFilter = trimToNull(query.getStatus());
        if (statusFilter != null) statusFilter = statusFilter.toUpperCase(Locale.ROOT);

        List<PacketRowVO> rows = new ArrayList<>();
        for (String period : state.periods) {
            boolean unlocked = state.isUnlocked(period);
            FileMeta meta = packets.get(period);
            boolean generated = meta != null;
            String status = generated ? STATUS_GENERATED : (unlocked ? STATUS_READY : STATUS_LOCKED);
            if (periodFilter != null && !periodFilter.equals(period)) continue;
            if (statusFilter != null && !statusFilter.equals(status)) continue;

            PacketRowVO vo = new PacketRowVO();
            vo.setPeriod(period);
            vo.setFormatCode(format.getCode());
            vo.setFormatName(format.getLabel());
            vo.setExt(format.getExt());
            vo.setUnlocked(unlocked);
            vo.setGenerated(generated);
            vo.setStatus(status);
            if (!unlocked) {
                vo.setLockReason(state.lockReason(period));
            }
            if (meta != null) {
                vo.setId(meta.getId());
                vo.setOriginName(meta.getOriginName());
                vo.setFileSize(meta.getFileSize() == null ? 0L : meta.getFileSize());
                vo.setSizeText(sizeText(meta.getFileSize()));
                vo.setGenerateName(meta.getUploadName());
                vo.setGenerateTime(meta.getUploadTime());
                vo.setDownloadCnt(meta.getDownloadCnt() == null ? 0 : meta.getDownloadCnt());
                vo.setRemark(meta.getRemark());
            }
            rows.add(vo);
        }

        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1 ? 10 : query.getPageSize();
        int from = Math.min((pageNum - 1) * pageSize, rows.size());
        int to = Math.min(from + pageSize, rows.size());
        return new PageResult<>(new ArrayList<>(rows.subList(from, to)), rows.size(), pageSize, pageNum);
    }

    @Override
    public List<PacketGenerateResult> generate(PacketGenerateRequest request) {
        if (request == null || !StringUtils.hasText(request.getModuleId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请先从总地图选择报送模块");
        }
        if (request.getPeriods() == null || request.getPeriods().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择要生成报文的期次");
        }
        MetaLookupApi.ModuleBrief module = metaLookupApi.module(request.getModuleId());
        if (module == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "模块不存在");
        }
        List<MetaLookupApi.ModelBrief> models = metaLookupApi.modelsOfModule(module.getId());
        ModuleState state = buildState(module.getId());
        PacketFormat format = PacketFormat.of(module.getModuleCode());

        LinkedHashSet<String> periods = new LinkedHashSet<>();
        for (String p : request.getPeriods()) {
            if (StringUtils.hasText(p)) periods.add(p.trim());
        }

        List<PacketGenerateResult> results = new ArrayList<>();
        for (String rawPeriod : periods) {
            PacketGenerateResult result = new PacketGenerateResult();
            result.setPeriod(rawPeriod);
            try {
                String period = ReportPeriod.normalizePeriod(rawPeriod);
                result.setPeriod(period);
                if (!state.periods.contains(period)) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "期次 " + period + " 无报表数据记录");
                }
                if (!state.isUnlocked(period)) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, state.lockReason(period));
                }
                GeneratedPacket generated = generateOne(module, models, format, period);
                result.setSuccess(true);
                result.setMessage("生成成功，共 " + generated.recordCount + " 条记录");
                result.setFileName(generated.fileName);
                result.setRecordCount(generated.recordCount);
            } catch (BusinessException e) {
                result.setSuccess(false);
                result.setMessage(e.getMessage());
            } catch (Exception e) {
                log.warn("生成报文失败 module={} period={}", module.getModuleCode(), rawPeriod, e);
                result.setSuccess(false);
                result.setMessage("生成失败：" + rootMessage(e));
            }
            results.add(result);
        }
        return results;
    }

    @Override
    public byte[] batchDownload(PacketBatchDownloadRequest request) {
        if (request == null || !StringUtils.hasText(request.getModuleId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "缺少所属模块");
        }
        if (request.getIds() == null || request.getIds().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择要下载的报文");
        }
        List<FileMeta> metas = fileMetaMapper.selectBatchIds(request.getIds());
        Map<String, FileMeta> byId = new LinkedHashMap<>();
        if (metas != null) {
            for (FileMeta m : metas) {
                if (m != null && FILE_TYPE_PACKET.equalsIgnoreCase(m.getFileType())
                        && request.getModuleId().equals(m.getModuleId())) {
                    byId.put(m.getId(), m);
                }
            }
        }
        List<FileMeta> ordered = new ArrayList<>();
        for (String id : request.getIds()) {
            FileMeta m = byId.get(id);
            if (m != null) ordered.add(m);
        }
        if (ordered.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "所选报文不存在或已删除");
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Set<String> usedNames = new HashSet<>();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (FileMeta meta : ordered) {
                Path path = storageService.resolve(meta.getFilePath());
                if (!Files.exists(path)) {
                    throw new BusinessException(ResultCode.DATA_NOT_FOUND,
                            "报文实体已丢失：" + meta.getOriginName());
                }
                byte[] bytes = Files.readAllBytes(path);
                String entryName = StringUtils.hasText(meta.getOriginName())
                        ? meta.getOriginName() : path.getFileName().toString();
                String candidate = entryName;
                int seq = 2;
                while (!usedNames.add(candidate)) {
                    int dot = entryName.lastIndexOf('.');
                    candidate = dot > 0
                            ? entryName.substring(0, dot) + "(" + seq++ + ")" + entryName.substring(dot)
                            : entryName + "(" + seq++ + ")";
                }
                zip.putNextEntry(new ZipEntry(candidate));
                zip.write(bytes);
                zip.closeEntry();
            }
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "打包报文失败：" + rootMessage(e));
        }
        for (FileMeta meta : ordered) {
            fileMetaMapper.increaseDownloadCnt(meta.getId());
        }
        return out.toByteArray();
    }

    // ---------------- 报文生成 ----------------

    private GeneratedPacket generateOne(MetaLookupApi.ModuleBrief module,
                                        List<MetaLookupApi.ModelBrief> models,
                                        PacketFormat format, String period) throws IOException {
        String dataDate = ReportPeriod.toDataDate(period);
        List<ModelData> blocks = new ArrayList<>();
        int total = 0;
        for (MetaLookupApi.ModelBrief model : models) {
            if (model == null || !StringUtils.hasText(model.getTableName())) continue;
            List<MetaLookupApi.FieldBrief> fields = metaLookupApi.enabledFieldsOfModel(model.getId());
            List<String> codes = new ArrayList<>();
            for (MetaLookupApi.FieldBrief f : fields) {
                if (f != null && StringUtils.hasText(f.getFieldCode())) {
                    codes.add(f.getFieldCode().trim().toUpperCase(Locale.ROOT));
                }
            }
            if (codes.isEmpty()) continue;
            String table = physicalTable(model);
            JdbcTemplate jdbc = isGbase(model) ? gbaseJdbcTemplate : jdbcTemplate;
            List<Map<String, String>> rows;
            try {
                rows = jdbc.query("SELECT * FROM " + table + " WHERE LOAD_DT = ? AND DELETED = 0 ORDER BY 1",
                        (rs, rowNum) -> {
                            Map<String, String> row = new LinkedHashMap<>();
                            for (String code : codes) {
                                Object value = null;
                                try {
                                    value = rs.getObject(code);
                                } catch (Exception ignore) {
                                    value = null;
                                }
                                row.put(code, text(value));
                            }
                            return row;
                        }, dataDate);
            } catch (Exception e) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR,
                        "读取报表「" + model.getModelName() + "」数据失败：" + rootMessage(e));
            }
            ModelData data = new ModelData();
            data.model = model;
            data.fields = fields;
            data.codes = codes;
            data.rows = rows == null ? Collections.emptyList() : rows;
            total += data.rows.size();
            blocks.add(data);
        }

        String sender = detectSender(blocks);
        String nowText = LocalDateTime.now().format(TIME_FMT);
        String content = "PIPE".equals(format.getStyle())
                ? renderPipe(format, period, blocks, total)
                : renderXml(format, module, period, sender, nowText, blocks, total);
        byte[] bytes = content.getBytes(GB18030);

        String originName = format.fileName(period);
        String[] sm3Out = new String[1];
        long[] sizeOut = new long[1];
        String relativePath;
        try (InputStream in = new ByteArrayInputStream(bytes)) {
            relativePath = storageService.save(in, format.getExt(), sm3Out, sizeOut);
        }
        String storedName = relativePath.substring(relativePath.lastIndexOf('/') + 1);

        LoginUser user = UserContext.get();
        String operatorId = user == null ? null : user.getUserId();
        String operatorName = user == null ? "SYSTEM"
                : (StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());
        LocalDateTime now = LocalDateTime.now();
        String remark = (total == 0 ? "零报送（0 条记录）" : "共 " + total + " 条记录")
                + "；格式：" + format.getLabel();

        synchronized (PACKET_SAVE_LOCK) {
            String oldPath = null;
            try {
                FileMeta existing = fileMetaMapper.selectOne(new QueryWrapper<FileMeta>()
                        .eq("MODULE_ID", module.getId())
                        .eq("PERIOD", period)
                        .eq("FILE_TYPE", FILE_TYPE_PACKET)
                        .orderByDesc("UPLOAD_TIME")
                        .last("LIMIT 1"), false);
                if (existing != null) {
                    oldPath = existing.getFilePath();
                    existing.setModuleCode(module.getModuleCode());
                    existing.setFileName(storedName);
                    existing.setOriginName(originName);
                    existing.setFileFormat(format.getExt());
                    existing.setFilePath(relativePath);
                    existing.setFileSize(sizeOut[0]);
                    existing.setSm3(sm3Out[0]);
                    existing.setStatus(STATUS_GENERATED);
                    existing.setRemark(remark);
                    existing.setUploadBy(operatorId);
                    existing.setUploadName(operatorName);
                    existing.setUploadTime(now);
                    existing.setDownloadCnt(0);
                    existing.setUpdateBy(user == null ? "SYSTEM" : user.getUsername());
                    existing.setUpdateTime(now);
                    fileMetaMapper.updateById(existing);
                } else {
                    FileMeta meta = new FileMeta();
                    meta.setModuleId(module.getId());
                    meta.setModuleCode(module.getModuleCode());
                    meta.setPeriod(period);
                    meta.setFileType(FILE_TYPE_PACKET);
                    meta.setFileName(storedName);
                    meta.setOriginName(originName);
                    meta.setFileFormat(format.getExt());
                    meta.setFilePath(relativePath);
                    meta.setFileSize(sizeOut[0]);
                    meta.setSm3(sm3Out[0]);
                    meta.setStatus(STATUS_GENERATED);
                    meta.setRemark(remark);
                    meta.setUploadBy(operatorId);
                    meta.setUploadName(operatorName);
                    meta.setUploadTime(now);
                    meta.setDownloadCnt(0);
                    meta.setCreateBy(user == null ? "SYSTEM" : user.getUsername());
                    fileMetaMapper.insert(meta);
                }
            } catch (RuntimeException | Error e) {
                // DB 写入/提交失败：清理刚落盘的新文件，避免孤儿文件
                storageService.delete(relativePath);
                log.warn("报文入库失败，已清理新文件 path={} err={}", relativePath, e.getMessage());
                throw e;
            }
            // 仅在 DB 更新/写入成功后才删除旧文件，避免 DB 失败时旧文件丢失
            if (StringUtils.hasText(oldPath) && !oldPath.equals(relativePath)) {
                storageService.delete(oldPath);
            }
        }
        log.info("报文生成成功 module={} period={} file={} rows={} size={}",
                module.getModuleCode(), period, originName, total, sizeOut[0]);
        GeneratedPacket gp = new GeneratedPacket();
        gp.fileName = originName;
        gp.recordCount = total;
        return gp;
    }

    private String renderXml(PacketFormat format, MetaLookupApi.ModuleBrief module, String period,
                             String sender, String nowText, List<ModelData> blocks, int total) {
        String root = format.getCode();
        StringBuilder sb = new StringBuilder(4096);
        sb.append("<?xml version=\"1.0\" encoding=\"GB18030\"?>\n");
        sb.append("<").append(root).append(">\n");
        sb.append("  <MSG_HEAD>\n");
        tag(sb, "    ", "MSG_TYPE", root);
        tag(sb, "    ", "MSG_NAME", module.getModuleName());
        tag(sb, "    ", "SENDER", sender);
        tag(sb, "    ", "PERIOD", period);
        tag(sb, "    ", "GENERATE_TIME", nowText);
        tag(sb, "    ", "RECORD_COUNT", String.valueOf(total));
        sb.append("  </MSG_HEAD>\n");
        sb.append("  <MSG_BODY>\n");
        for (ModelData block : blocks) {
            sb.append("    <MODEL code=\"").append(xml(block.model.getModelCode())).append("\" name=\"")
                    .append(xml(block.model.getModelName())).append("\">\n");
            for (Map<String, String> row : block.rows) {
                sb.append("      <RECORD>\n");
                for (String code : block.codes) {
                    sb.append("        <").append(code).append(">")
                            .append(xml(row.get(code))).append("</").append(code).append(">\n");
                }
                sb.append("      </RECORD>\n");
            }
            sb.append("    </MODEL>\n");
        }
        sb.append("  </MSG_BODY>\n");
        sb.append("</").append(root).append(">\n");
        return sb.toString();
    }

    private String renderPipe(PacketFormat format, String period, List<ModelData> blocks, int total) {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("H|").append(format.getCode()).append("|100|001|01|").append(period)
                .append("|").append(total).append("\r\n");
        for (ModelData block : blocks) {
            for (Map<String, String> row : block.rows) {
                sb.append("D|").append(pipe(block.model.getModelCode()));
                for (String code : block.codes) {
                    sb.append("|").append(pipe(row.get(code)));
                }
                sb.append("\r\n");
            }
        }
        sb.append("T|").append(total).append("\r\n");
        return sb.toString();
    }

    private void tag(StringBuilder sb, String indent, String name, String value) {
        sb.append(indent).append("<").append(name).append(">")
                .append(xml(value)).append("</").append(name).append(">\n");
    }

    private String detectSender(List<ModelData> blocks) {
        for (ModelData block : blocks) {
            for (Map<String, String> row : block.rows) {
                for (String field : ORG_FIELDS) {
                    String v = row.get(field);
                    if (StringUtils.hasText(v)) return v;
                }
            }
        }
        return "000000000000";
    }

    // ---------------- 解锁状态 ----------------

    private ModuleState buildState(String moduleId) {
        ModuleState state = new ModuleState();
        List<MetaLookupApi.ModelBrief> models = metaLookupApi.modelsOfModule(moduleId);
        Set<String> modelIds = new HashSet<>();
        for (MetaLookupApi.ModelBrief m : models) {
            if (m != null && StringUtils.hasText(m.getId())) modelIds.add(m.getId());
        }
        // 流程实例：同一模型同一期次取最新一条（按创建时间升序覆盖）
        Map<String, Map<String, String>> latest = new HashMap<>();
        if (!modelIds.isEmpty()) {
            jdbcTemplate.query("SELECT BIZ_ID, STATUS FROM SYS_WF_INSTANCE "
                            + "WHERE DELETED = 0 AND BIZ_TYPE = 'REPORT_GENERATION' "
                            + "ORDER BY CREATE_TIME ASC, ID ASC",
                    rs -> {
                        String bizId = rs.getString("BIZ_ID");
                        String status = rs.getString("STATUS");
                        if (!StringUtils.hasText(bizId) || !bizId.contains("|")) return;
                        int idx = bizId.indexOf('|');
                        String modelId = bizId.substring(0, idx);
                        String period = bizId.substring(idx + 1);
                        if (!modelIds.contains(modelId) || !StringUtils.hasText(period)) return;
                        latest.computeIfAbsent(period, k -> new HashMap<>()).put(modelId, status);
                    });
        }
        // 报表生成记录中的期次也纳入列表（未走流程的期次展示为未解锁）
        List<String> genPeriods = jdbcTemplate.queryForList(
                "SELECT DISTINCT PERIOD FROM SYS_REPORT_GENERATION WHERE MODULE_ID = ? AND DELETED = 0",
                String.class, moduleId);
        if (genPeriods != null) {
            for (String p : genPeriods) {
                if (StringUtils.hasText(p)) latest.computeIfAbsent(p.trim(), k -> new HashMap<>());
            }
        }
        // 已生成的报文期次
        for (FileMeta meta : packetByPeriod(moduleId).values()) {
            if (StringUtils.hasText(meta.getPeriod())) {
                latest.computeIfAbsent(meta.getPeriod().trim(), k -> new HashMap<>());
            }
        }
        state.statuses = latest;
        state.periods = new ArrayList<>(latest.keySet());
        state.periods.sort(Comparator.reverseOrder());
        return state;
    }

    private Map<String, FileMeta> packetByPeriod(String moduleId) {
        List<FileMeta> metas = fileMetaMapper.selectList(new QueryWrapper<FileMeta>()
                .eq("MODULE_ID", moduleId)
                .eq("FILE_TYPE", FILE_TYPE_PACKET)
                .orderByAsc("UPLOAD_TIME"));
        Map<String, FileMeta> map = new HashMap<>();
        if (metas != null) {
            for (FileMeta m : metas) {
                if (StringUtils.hasText(m.getPeriod())) map.put(m.getPeriod().trim(), m);
            }
        }
        return map;
    }

    private static class ModuleState {
        List<String> periods = new ArrayList<>();
        Map<String, Map<String, String>> statuses = new HashMap<>();

        boolean isUnlocked(String period) {
            Map<String, String> byModel = statuses.get(period);
            if (byModel == null || byModel.isEmpty()) return false;
            for (String st : byModel.values()) {
                if (!"APPROVED".equalsIgnoreCase(st)) return false;
            }
            return true;
        }

        String lockReason(String period) {
            Map<String, String> byModel = statuses.get(period);
            if (byModel == null || byModel.isEmpty()) {
                return "期次 " + period + " 尚无已完成的审批流程";
            }
            for (String st : byModel.values()) {
                if ("RUNNING".equalsIgnoreCase(st)) {
                    return "期次 " + period + " 的事项流程仍在审批中";
                }
            }
            for (String st : byModel.values()) {
                if ("REJECTED".equalsIgnoreCase(st)) {
                    return "期次 " + period + " 的事项流程存在驳回，尚未重新办结";
                }
            }
            return "期次 " + period + " 的事项流程尚未全部办结";
        }
    }

    private static class ModelData {
        MetaLookupApi.ModelBrief model;
        List<MetaLookupApi.FieldBrief> fields;
        List<String> codes;
        List<Map<String, String>> rows;
    }

    private static class GeneratedPacket {
        String fileName;
        int recordCount;
    }

    // ---------------- 辅助 ----------------

    private boolean isGbase(MetaLookupApi.ModelBrief model) {
        return "GBASE".equalsIgnoreCase(model.getDataLayer());
    }

    private String physicalTable(MetaLookupApi.ModelBrief model) {
        String base = model.getTableName().trim().toUpperCase(Locale.ROOT);
        if (!SAFE_IDENT.matcher(base).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "非法的报表表名：" + model.getTableName());
        }
        return isGbase(model) ? TableNaming.reportTable(base) : base;
    }

    private String text(Object value) {
        if (value == null) return "";
        if (value instanceof BigDecimal) return ((BigDecimal) value).stripTrailingZeros().toPlainString();
        if (value instanceof Timestamp) return ((Timestamp) value).toLocalDateTime().format(TIME_FMT);
        if (value instanceof java.sql.Date) return value.toString();
        if (value instanceof java.sql.Time) return value.toString();
        return String.valueOf(value).trim();
    }

    private String xml(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '"': sb.append("&quot;"); break;
                case '\'': sb.append("&apos;"); break;
                default:
                    if (c >= 0x20 || c == '\t' || c == '\n' || c == '\r') sb.append(c);
            }
        }
        return sb.toString();
    }

    private String pipe(String s) {
        if (s == null) return "";
        return s.replace("|", "/").replace("\r", " ").replace("\n", " ");
    }

    private String sizeText(Long bytes) {
        if (bytes == null || bytes <= 0) return "0 B";
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format("%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format("%.1f MB", mb);
        return String.format("%.2f GB", mb / 1024.0);
    }

    private String trimToNull(String s) {
        if (s == null) return null;
        String v = s.trim();
        return v.isEmpty() ? null : v;
    }

    private String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        String msg = t.getMessage();
        if (msg == null || msg.trim().isEmpty()) msg = t.getClass().getSimpleName();
        return msg.length() > 200 ? msg.substring(0, 200) : msg;
    }
}
