package com.bank.report.common.util;

import cn.hutool.crypto.SmUtil;
import cn.hutool.crypto.symmetric.SM4;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 国密工具：SM3 摘要、SM4 对称加解密
 * 敏感字段（客户姓名、证件号、账号）落库前加密，展示时脱敏
 */
public final class CryptoUtil {

    private final byte[] sm4Key;
    /** 轮换过渡期历史密钥：仅用于解密存量密文，新加密始终使用主密钥 */
    private final List<byte[]> legacyKeys;

    public CryptoUtil(String sm4KeyHex) {
        this(sm4KeyHex, null);
    }

    public CryptoUtil(String sm4KeyHex, String legacyKeysHex) {
        byte[] key = hexToBytes(sm4KeyHex);
        if (key.length != 16) {
            throw new IllegalArgumentException("SM4 密钥必须为 16 字节（32 位十六进制）");
        }
        this.sm4Key = key;
        List<byte[]> legacy = new ArrayList<>();
        if (legacyKeysHex != null && !legacyKeysHex.trim().isEmpty()) {
            for (String part : legacyKeysHex.split(",")) {
                String hex = part.trim();
                if (hex.isEmpty()) {
                    continue;
                }
                byte[] old = hexToBytes(hex);
                if (old.length != 16) {
                    throw new IllegalArgumentException("SM4 历史密钥必须为 16 字节（32 位十六进制）");
                }
                legacy.add(old);
            }
        }
        this.legacyKeys = Collections.unmodifiableList(legacy);
    }

    public String sm3(String value) {
        return value == null ? null : SmUtil.sm3(value);
    }

    public String encrypt(String plainText) {
        if (plainText == null) {
            return null;
        }
        return sm4().encryptHex(plainText);
    }

    public String decrypt(String cipherText) {
        if (cipherText == null) {
            return null;
        }
        RuntimeException last = null;
        try {
            return sm4().decryptStr(cipherText);
        } catch (RuntimeException e) {
            last = e;
        }
        // 主密钥解密失败时尝试历史密钥（密钥轮换过渡期）
        for (byte[] oldKey : legacyKeys) {
            try {
                return SmUtil.sm4(oldKey).decryptStr(cipherText);
            } catch (RuntimeException ignored) {
                // 继续尝试下一个历史密钥
            }
        }
        throw last;
    }

    private SM4 sm4() {
        return SmUtil.sm4(sm4Key);
    }

    private static byte[] hexToBytes(String hex) {
        if (hex == null || hex.length() % 2 != 0) {
            throw new IllegalArgumentException("SM4 密钥格式错误");
        }
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            int high = Character.digit(hex.charAt(i * 2), 16);
            int low = Character.digit(hex.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) {
                throw new IllegalArgumentException("SM4 密钥格式错误");
            }
            bytes[i] = (byte) ((high << 4) + low);
        }
        return bytes;
    }

    /** 敏感信息脱敏：保留前 3 后 4 */
    public static String mask(String value) {
        if (value == null || value.length() <= 7) {
            return value;
        }
        return value.substring(0, 3) + "****" + value.substring(value.length() - 4);
    }

    /** SM3 摘要（SmUtil.sm3(String) 内部按 UTF-8 编码处理） */
    public String sm3Utf8(String value) {
        return sm3(value);
    }
}
