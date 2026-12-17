package com.bank.report.system.file.service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 各报送模块对应的报文格式定义。
 * <p>
 * 外管局模块为 XML（GB18030）；个人银行账户报送为人行 EABS 竖线分隔文本；
 * 税局模块为 TIPS XML。文件名按模块前缀 + 期次命名。
 */
public final class PacketFormat {

    private static final Map<String, PacketFormat> FORMATS = new LinkedHashMap<>();

    static {
        FORMATS.put("FIN_ASSET_LIAB", new PacketFormat("FAL", "XML · FAL 报文", "xml", "XML", "FAL_%s.XML"));
        FORMATS.put("FCASH_DEPOSIT", new PacketFormat("CWD", "XML · CWD 报文", "xml", "XML", "CWD_%s.XML"));
        FORMATS.put("CARD_OVERSEAS_TXN", new PacketFormat("CRD", "XML · 银行卡境外交易报文", "xml", "XML", "CRD_%s.XML"));
        FORMATS.put("FX_ACCOUNT", new PacketFormat("ACC", "XML · 外汇账户报文", "xml", "XML", "ACC_%s.XML"));
        FORMATS.put("NONRESIDENT_TRANSFER", new PacketFormat("BOP", "XML · 境内划转报文", "xml", "XML", "BOP_%s.XML"));
        FORMATS.put("FX_SETTLEMENT_LARGE", new PacketFormat("JSH", "XML · 结售汇报文", "xml", "XML", "JSH_%s.XML"));
        FORMATS.put("SUSPECT_FX_VIOLATION", new PacketFormat("AML", "XML · 反洗钱/违规线索报文", "xml", "XML", "AML_%s.XML"));
        FORMATS.put("PERSONAL_BANK_ACCOUNT", new PacketFormat("EABS", "TXT · EABS 竖线分隔报文", "txt", "PIPE", "EABS_100_001_01_%s.TXT"));
        FORMATS.put("TAX_ACCOUNT", new PacketFormat("TIPS", "XML · TIPS 报文", "xml", "XML", "TIPS_TAX_%s.XML"));
        FORMATS.put("bccs", new PacketFormat("CFA", "XML · CFA 资本项目报文", "xml", "XML", "CFA_%s.XML"));
    }

    /** 报文格式编码（XML 根节点名 / 文本头标识） */
    private final String code;
    /** 格式说明 */
    private final String label;
    /** 扩展名（小写，不带点） */
    private final String ext;
    /** 生成样式：XML / PIPE */
    private final String style;
    /** 文件名模板，%s 为期次 */
    private final String namePattern;

    private PacketFormat(String code, String label, String ext, String style, String namePattern) {
        this.code = code;
        this.label = label;
        this.ext = ext;
        this.style = style;
        this.namePattern = namePattern;
    }

    public static PacketFormat of(String moduleCode) {
        if (moduleCode == null) {
            return generic("MSG");
        }
        PacketFormat f = FORMATS.get(moduleCode);
        if (f != null) return f;
        // 未知模块按通用 XML 报文输出
        String upper = moduleCode.toUpperCase(Locale.ROOT);
        String code = upper.length() > 8 ? upper.substring(0, 8) : upper;
        return generic(code.isEmpty() ? "MSG" : code);
    }

    private static PacketFormat generic(String code) {
        return new PacketFormat(code, "XML · 通用报文", "xml", "XML", code + "_%s.XML");
    }

    public String fileName(String period) {
        return String.format(namePattern, period);
    }

    public String getCode() { return code; }
    public String getLabel() { return label; }
    public String getExt() { return ext; }
    public String getStyle() { return style; }
}
