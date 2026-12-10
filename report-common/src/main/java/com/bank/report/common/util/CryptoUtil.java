package com.bank.report.common.util;

import cn.hutool.crypto.SmUtil;
import cn.hutool.crypto.symmetric.SM4;

/**
 * 国密工具：SM3 摘要、SM4 对称加解密
 * 敏感字段（客户姓名、证件号、账号）落库前加密，展示时脱敏
 */
public final class CryptoUtil {

    private final byte[] sm4Key;

    public CryptoUtil(String sm4KeyHex) {
        byte[] key = hexToBytes(sm4KeyHex);
        if (key.length != 16) {
            throw new IllegalArgumentException("SM4 密钥必须为 16 字节（32 位十六进制）");
        }
        this.sm4Key = key;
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
        return sm4().decryptStr(cipherText);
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
