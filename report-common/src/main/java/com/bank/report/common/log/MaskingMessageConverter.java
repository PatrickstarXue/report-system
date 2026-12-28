package com.bank.report.common.log;

import ch.qos.logback.classic.pattern.MessageConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

import java.util.regex.Pattern;

/**
 * 日志消息脱敏转换器（P6/E-6）。
 * 只处理日志消息体（不触碰堆栈行），对身份证号、手机号、Bearer/字段式口令密钥做掩码，
 * 避免敏感数据经日志文件泄露给低权限运维/开发人员。
 */
public class MaskingMessageConverter extends MessageConverter {

    /** 18 位身份证：保留前 6 后 4 */
    private static final Pattern ID_CARD = Pattern.compile("(?<!\\d)(\\d{6})\\d{8}(\\d{3}[\\dXx])(?!\\d)");
    /** 11 位手机号：保留前 3 后 4 */
    private static final Pattern MOBILE = Pattern.compile("(?<!\\d)(1[3-9]\\d)\\d{4}(\\d{4})(?!\\d)");
    /** Authorization: Bearer xxx */
    private static final Pattern BEARER = Pattern.compile("(?i)(bearer\\s+)[A-Za-z0-9._\\-+/=]{8,}");
    /** JSON / kv 形式的敏感字段 */
    private static final Pattern SECRET_FIELD = Pattern.compile(
            "(?i)(\"?(?:password|passwd|pwd|oldPassword|newPassword|token|accessToken|jwt|secret|api[-_]?key|authorization|sm4[-_]?key)\"?\\s*[:=]\\s*\"?)(?!bearer\\b)(?!\\*\\*\\*)([^\"\\s,;&}]+)");

    @Override
    public String convert(ILoggingEvent event) {
        return mask(super.convert(event));
    }

    public static String mask(String message) {
        if (message == null || message.isEmpty()) {
            return message;
        }
        String masked = ID_CARD.matcher(message).replaceAll("$1********$2");
        masked = MOBILE.matcher(masked).replaceAll("$1****$2");
        masked = BEARER.matcher(masked).replaceAll("$1***");
        masked = SECRET_FIELD.matcher(masked).replaceAll("$1***");
        return masked;
    }
}
