package com.bank.report.common.util;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 密码工具：BCrypt 单向散列 + 复杂度校验
 */
public final class PasswordUtil {

    private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder();

    private static final Pattern UPPER = Pattern.compile("[A-Z]");
    private static final Pattern LOWER = Pattern.compile("[a-z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");
    private static final Pattern SPECIAL = Pattern.compile("[^a-zA-Z0-9]");

    /** BCrypt 只取前 72 字节，超长口令会被截断，必须显式拒绝以免截断绕过（CVE-2025-22228） */
    public static final int MAX_PASSWORD_BYTES = 72;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String UPPER_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER_CHARS = "abcdefghijkmnpqrstuvwxyz";
    private static final String DIGIT_CHARS = "23456789";
    private static final String SPECIAL_CHARS = "!@#$%^&*";

    private PasswordUtil() {
    }

    /**
     * 生成一次性随机强口令（至少 1 个大写、小写、数字、特殊字符）
     */
    public static String generateRandomPassword(int length) {
        int len = Math.max(length, 12);
        List<Character> chars = new ArrayList<>(len);
        chars.add(pick(UPPER_CHARS));
        chars.add(pick(LOWER_CHARS));
        chars.add(pick(DIGIT_CHARS));
        chars.add(pick(SPECIAL_CHARS));
        String all = UPPER_CHARS + LOWER_CHARS + DIGIT_CHARS + SPECIAL_CHARS;
        for (int i = chars.size(); i < len; i++) {
            chars.add(pick(all));
        }
        Collections.shuffle(chars, RANDOM);
        StringBuilder sb = new StringBuilder(len);
        for (Character c : chars) {
            sb.append(c);
        }
        return sb.toString();
    }

    private static char pick(String source) {
        return source.charAt(RANDOM.nextInt(source.length()));
    }

    public static String encode(String rawPassword) {
        if (rawPassword == null || utf8Length(rawPassword) > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("口令长度超过 BCrypt 上限 " + MAX_PASSWORD_BYTES + " 字节");
        }
        return ENCODER.encode(rawPassword);
    }

    public static boolean matches(String rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null) {
            return false;
        }
        // 超过 72 字节直接判失败，避免不同长口令因截断而互相通过
        if (utf8Length(rawPassword) > MAX_PASSWORD_BYTES) {
            return false;
        }
        return ENCODER.matches(rawPassword, encodedPassword);
    }

    private static int utf8Length(String password) {
        return password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
    }

    /**
     * 密码复杂度：长度 8-32，且同时包含大写、小写、数字、特殊字符
     */
    public static boolean checkComplexity(String password, boolean required, int minLength, int maxLength) {
        if (password == null) {
            return false;
        }
        int length = password.length();
        if (length < minLength || length > maxLength) {
            return false;
        }
        if (utf8Length(password) > MAX_PASSWORD_BYTES) {
            return false;
        }
        if (!required) {
            return true;
        }
        return UPPER.matcher(password).find()
                && LOWER.matcher(password).find()
                && DIGIT.matcher(password).find()
                && SPECIAL.matcher(password).find();
    }
}
