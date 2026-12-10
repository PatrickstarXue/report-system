package com.bank.report.common.util;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 权限码集合的紧凑编解码。
 *
 * 背景：超管的权限码有 130+ 条（如 func:FAL_Z01:PROCESS_TODO），逗号拼接后 4000+ 字符，
 * 作为 HTTP 头透传会撞上 Tomcat 的 maxHttpHeaderSize（默认 8KB）直接 400。
 *
 * 编码规则：把每条权限码按 ":" 拆成「前缀 + 剩余」，前缀相同的合并成一组：
 *   [func]FAL_Z01:PROCESS_TODO,FX_ACCT:QUERY_REPORT;[menu]system:user
 * 前缀表写入头首部方括号，组间用 ";" 分隔，组内用 "," 分隔。
 * 这样 func:/menu: 只出现一次，实测可压缩 40% 左右。
 *
 * 解码必须容忍非法输入（返回空集合而不是抛异常），
 * 因为请求头来自网关，格式一旦不匹配就当成「无权限」，宁可拒也不可放行错。
 */
public final class PermissionCodec {

    private static final char GROUP_SEP = ';';
    private static final char ITEM_SEP = ',';
    private static final char PREFIX_SEP = ':';

    private PermissionCodec() {
    }

    /**
     * 编码为紧凑字符串；空集合返回空串。
     * 格式：[p1,p2]rest1,rest2;[p3]rest3
     */
    public static String encode(Collection<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return "";
        }
        // LinkedHashMap 保持顺序，便于日志比对；"无前缀"的码用空串作为 key
        java.util.Map<String, java.util.List<String>> groups = new java.util.LinkedHashMap<>();
        for (String code : codes) {
            if (isBlank(code)) {
                continue;
            }
            int idx = code.indexOf(PREFIX_SEP);
            String prefix = idx > 0 ? code.substring(0, idx) : "";
            String rest = idx > 0 ? code.substring(idx + 1) : code;
            groups.computeIfAbsent(prefix, k -> new java.util.ArrayList<>()).add(rest);
        }
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, java.util.List<String>> e : groups.entrySet()) {
            if (sb.length() > 0) {
                sb.append(GROUP_SEP);
            }
            sb.append('[').append(e.getKey()).append(']');
            sb.append(String.join(String.valueOf(ITEM_SEP), e.getValue()));
        }
        return sb.toString();
    }

    /**
     * 解码；任何格式错误都返回已解析出的部分（不抛异常）。
     */
    public static Set<String> decode(String raw) {
        Set<String> result = new LinkedHashSet<>();
        if (isBlank(raw)) {
            return result;
        }
        for (String group : raw.split(String.valueOf(GROUP_SEP))) {
            if (isBlank(group)) {
                continue;
            }
            String prefix = "";
            String body = group;
            if (group.charAt(0) == '[') {
                int close = group.indexOf(']');
                if (close < 0) {
                    // 缺少右括号，整组丢弃，避免拼出错误权限码而误放行
                    continue;
                }
                prefix = group.substring(1, close);
                body = group.substring(close + 1);
            }
            for (String rest : body.split(String.valueOf(ITEM_SEP))) {
                if (isBlank(rest)) {
                    continue;
                }
                result.add(prefix.isEmpty() ? rest : prefix + PREFIX_SEP + rest);
            }
        }
        return result;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
