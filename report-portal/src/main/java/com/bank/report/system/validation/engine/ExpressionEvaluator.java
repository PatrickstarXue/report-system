package com.bank.report.system.validation.engine;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * 轻量校验规则表达式引擎（解析与求值纯 JDK 实现，tokenize 结果用进程内缓存复用）
 *
 * 支持语法：
 *   数值、字符串（单/双引号）、字段编码、TRUE/FALSE/NULL
 *   四则运算 + - * / %、比较 = == != <> > >= < <=、逻辑 AND OR NOT（支持 && || !）
 *   括号、函数调用
 *
 * 内置函数：IS_NULL、NOT_NULL、COALESCE、LEN、ABS、ROUND、CEIL、FLOOR、
 *          UPPER、LOWER、TRIM、CONTAINS、REGEX、NUM
 *
 * 说明：聚合函数 SUM/AVG/MAX/MIN/COUNT 由校验服务在 TABLE/PERIOD 级规则执行前
 * 预替换为具体数值，本引擎不直接计算。
 */
public final class ExpressionEvaluator {

    public static class ExpressionException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public ExpressionException(String message) {
            super(message);
        }
    }

    private enum Type { NUMBER, STRING, IDENT, OP, LPAREN, RPAREN, COMMA, END }

    private static final class Token {
        private final Type type;
        private final String text;

        private Token(Type type, String text) {
            this.type = type;
            this.text = text;
        }
    }

    /** 表达式长度上限，防止超长表达式消耗解析/求值资源 */
    private static final int MAX_EXPRESSION_LENGTH = 4000;
    /** token 数量上限 */
    private static final int MAX_TOKEN_COUNT = 2000;
    /** 递归下降嵌套深度上限（括号 / NOT / 一元运算符） */
    private static final int MAX_NESTING_DEPTH = 64;
    /** 正则表达式长度上限 */
    private static final int MAX_REGEX_LENGTH = 500;
    /** 单次正则匹配超时时间，兜底 ReDoS 回溯 */
    private static final long REGEX_TIMEOUT_NANOS = TimeUnit.MILLISECONDS.toNanos(200);

    /** tokenize 是纯函数：同一表达式可在不同数据行复用同一份不可变 token 列表 */
    private static final Cache<String, List<Token>> TOKEN_CACHE = Caffeine.newBuilder()
            .maximumSize(2000)
            .expireAfterAccess(30, TimeUnit.MINUTES)
            .build();

    /** 编译后的正则缓存，避免每行重复编译 */
    private static final Cache<String, Pattern> REGEX_CACHE = Caffeine.newBuilder()
            .maximumSize(500)
            .expireAfterAccess(30, TimeUnit.MINUTES)
            .build();

    private final List<Token> tokens;
    private final Map<String, Object> vars;
    private int pos;
    private int depth;

    private ExpressionEvaluator(List<Token> tokens, Map<String, Object> vars) {
        this.tokens = tokens;
        this.vars = vars;
    }

    private void enter() {
        if (++depth > MAX_NESTING_DEPTH) {
            throw new ExpressionException("表达式嵌套层级超过上限 " + MAX_NESTING_DEPTH);
        }
    }

    private void exit() {
        depth--;
    }

    /**
     * 执行表达式，返回表达式是否成立。
     *
     * 校验规则口径：表达式描述的是「不通过」条件，返回 true 表示命中该条件，
     * 即该条数据校验不通过。
     */
    public static boolean test(String expression, Map<String, Object> variables) {
        if (expression == null || expression.trim().isEmpty()) {
            throw new ExpressionException("规则表达式为空");
        }
        if (expression.length() > MAX_EXPRESSION_LENGTH) {
            throw new ExpressionException("规则表达式过长（上限 " + MAX_EXPRESSION_LENGTH + " 字符）");
        }
        try {
            ExpressionEvaluator evaluator = new ExpressionEvaluator(
                    TOKEN_CACHE.get(expression, ExpressionEvaluator::tokenize), variables);
            Object value = evaluator.or();
            if (evaluator.peek().type != Type.END) {
                throw new ExpressionException("表达式存在无法解析的内容：" + evaluator.peek().text);
            }
            return truthy(value);
        } catch (StackOverflowError e) {
            throw new ExpressionException("表达式过于复杂，请简化后重试");
        }
    }

    // ---------------- 词法分析 ----------------

    private static List<Token> tokenize(String src) {
        List<Token> list = new ArrayList<>();
        int i = 0;
        int n = src.length();
        while (i < n) {
            char c = src.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (c == '(') {
                list.add(new Token(Type.LPAREN, "("));
                i++;
                continue;
            }
            if (c == ')') {
                list.add(new Token(Type.RPAREN, ")"));
                i++;
                continue;
            }
            if (c == ',') {
                list.add(new Token(Type.COMMA, ","));
                i++;
                continue;
            }
            if (c == '\'' || c == '"') {
                char quote = c;
                i++;
                StringBuilder sb = new StringBuilder();
                while (i < n && src.charAt(i) != quote) {
                    sb.append(src.charAt(i));
                    i++;
                }
                if (i >= n) {
                    throw new ExpressionException("字符串缺少结束引号");
                }
                i++;
                list.add(new Token(Type.STRING, sb.toString()));
                continue;
            }
            if (Character.isDigit(c)) {
                int start = i;
                while (i < n && (Character.isDigit(src.charAt(i)) || src.charAt(i) == '.')) {
                    i++;
                }
                list.add(new Token(Type.NUMBER, src.substring(start, i)));
                continue;
            }
            if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < n && (Character.isLetterOrDigit(src.charAt(i)) || src.charAt(i) == '_')) {
                    i++;
                }
                String word = src.substring(start, i).toUpperCase();
                if ("AND".equals(word) || "OR".equals(word) || "NOT".equals(word)
                        || "TRUE".equals(word) || "FALSE".equals(word) || "NULL".equals(word)) {
                    list.add(new Token(Type.OP, word));
                } else {
                    list.add(new Token(Type.IDENT, word));
                }
                continue;
            }
            String two = i + 1 < n ? src.substring(i, i + 2) : "";
            if (Arrays.asList(">=", "<=", "!=", "<>", "==", "&&", "||").contains(two)) {
                String op = "&&".equals(two) ? "AND" : "||".equals(two) ? "OR" : two;
                list.add(new Token(Type.OP, op));
                i += 2;
                continue;
            }
            if ("+-*/%=<>!".indexOf(c) >= 0) {
                list.add(new Token(Type.OP, String.valueOf(c)));
                i++;
                continue;
            }
            throw new ExpressionException("表达式包含非法字符：" + c);
        }
        if (list.size() > MAX_TOKEN_COUNT) {
            throw new ExpressionException("表达式过于复杂（token 数超过上限 " + MAX_TOKEN_COUNT + "）");
        }
        list.add(new Token(Type.END, ""));
        return Collections.unmodifiableList(list);
    }

    // ---------------- 语法分析 + 求值 ----------------

    private Token peek() {
        return tokens.get(pos);
    }

    private boolean matchOp(String... values) {
        Token t = tokens.get(pos);
        if (t.type != Type.OP) {
            return false;
        }
        for (String v : values) {
            if (v.equals(t.text)) {
                return true;
            }
        }
        return false;
    }

    private void expect(Type type) {
        if (tokens.get(pos).type != type) {
            throw new ExpressionException("表达式语法错误，期望 " + type + "，实际：" + tokens.get(pos).text);
        }
        pos++;
    }

    private Object or() {
        enter();
        try {
            Object left = and();
            while (matchOp("OR")) {
                pos++;
                Object right = and();
                left = truthy(left) || truthy(right);
            }
            return left;
        } finally {
            exit();
        }
    }

    private Object and() {
        Object left = not();
        while (matchOp("AND")) {
            pos++;
            Object right = not();
            left = truthy(left) && truthy(right);
        }
        return left;
    }

    private Object not() {
        enter();
        try {
            if (matchOp("NOT", "!")) {
                pos++;
                return !truthy(not());
            }
            return compare();
        } finally {
            exit();
        }
    }

    private Object compare() {
        Object left = add();
        if (matchOp("=", "==", "!=", "<>", ">", ">=", "<", "<=")) {
            String op = tokens.get(pos).text;
            pos++;
            Object right = add();
            return compareValues(op, left, right);
        }
        return left;
    }

    private Object add() {
        Object left = mul();
        while (matchOp("+", "-")) {
            String op = tokens.get(pos).text;
            pos++;
            Object right = mul();
            left = arithmetic(op, left, right);
        }
        return left;
    }

    private Object mul() {
        Object left = unary();
        while (matchOp("*", "/", "%")) {
            String op = tokens.get(pos).text;
            pos++;
            Object right = unary();
            left = arithmetic(op, left, right);
        }
        return left;
    }

    private Object unary() {
        enter();
        try {
            if (matchOp("-")) {
                pos++;
                BigDecimal v = number(unary());
                return v == null ? null : v.negate();
            }
            if (matchOp("+")) {
                pos++;
                return unary();
            }
            return primary();
        } finally {
            exit();
        }
    }

    private Object primary() {
        Token t = tokens.get(pos);
        switch (t.type) {
            case NUMBER:
                pos++;
                return new BigDecimal(t.text);
            case STRING:
                pos++;
                return t.text;
            case LPAREN: {
                pos++;
                Object v = or();
                expect(Type.RPAREN);
                return v;
            }
            case IDENT: {
                pos++;
                if (tokens.get(pos).type == Type.LPAREN) {
                    return function(t.text);
                }
                if (!vars.containsKey(t.text)) {
                    throw new ExpressionException("未知字段或变量：" + t.text);
                }
                return vars.get(t.text);
            }
            case OP:
                if ("TRUE".equals(t.text)) {
                    pos++;
                    return Boolean.TRUE;
                }
                if ("FALSE".equals(t.text)) {
                    pos++;
                    return Boolean.FALSE;
                }
                if ("NULL".equals(t.text)) {
                    pos++;
                    return null;
                }
                break;
            default:
                break;
        }
        throw new ExpressionException("表达式语法错误，位置：" + t.text);
    }

    private Object function(String name) {
        expect(Type.LPAREN);
        List<Object> args = new ArrayList<>();
        if (peek().type != Type.RPAREN) {
            args.add(or());
            while (peek().type == Type.COMMA) {
                pos++;
                args.add(or());
            }
        }
        expect(Type.RPAREN);
        return call(name, args);
    }

    private Object call(String name, List<Object> args) {
        switch (name) {
            case "IS_NULL":
                requireArgs(name, args, 1);
                return args.get(0) == null;
            case "NOT_NULL":
                requireArgs(name, args, 1);
                return args.get(0) != null;
            case "COALESCE":
                for (Object arg : args) {
                    if (arg != null) {
                        return arg;
                    }
                }
                return null;
            case "LEN": {
                requireArgs(name, args, 1);
                return args.get(0) == null ? BigDecimal.ZERO : new BigDecimal(str(args.get(0)).length());
            }
            case "ABS": {
                requireArgs(name, args, 1);
                BigDecimal v = number(args.get(0));
                return v == null ? null : v.abs();
            }
            case "ROUND": {
                if (args.isEmpty() || args.size() > 2) {
                    throw new ExpressionException("函数 ROUND 需要 1-2 个参数");
                }
                BigDecimal v = number(args.get(0));
                if (v == null) {
                    return null;
                }
                int scale = args.size() == 2 ? number(args.get(1)).intValue() : 0;
                return v.setScale(scale, RoundingMode.HALF_UP);
            }
            case "CEIL": {
                requireArgs(name, args, 1);
                BigDecimal v = number(args.get(0));
                return v == null ? null : v.setScale(0, RoundingMode.CEILING);
            }
            case "FLOOR": {
                requireArgs(name, args, 1);
                BigDecimal v = number(args.get(0));
                return v == null ? null : v.setScale(0, RoundingMode.FLOOR);
            }
            case "UPPER":
                requireArgs(name, args, 1);
                return args.get(0) == null ? null : str(args.get(0)).toUpperCase();
            case "LOWER":
                requireArgs(name, args, 1);
                return args.get(0) == null ? null : str(args.get(0)).toLowerCase();
            case "TRIM":
                requireArgs(name, args, 1);
                return args.get(0) == null ? null : str(args.get(0)).trim();
            case "CONTAINS":
                requireArgs(name, args, 2);
                return args.get(0) != null && args.get(1) != null && str(args.get(0)).contains(str(args.get(1)));
            case "REGEX": {
                requireArgs(name, args, 2);
                if (args.get(0) == null || args.get(1) == null) {
                    return Boolean.FALSE;
                }
                return regexMatches(str(args.get(0)), str(args.get(1)));
            }
            case "NUM": {
                requireArgs(name, args, 1);
                return number(args.get(0));
            }
            case "SUM":
            case "AVG":
            case "MAX":
            case "MIN":
            case "COUNT":
                throw new ExpressionException("聚合函数仅支持在 TABLE / PERIOD 级规则中使用");
            default:
                throw new ExpressionException("不支持的函数：" + name);
        }
    }

    /** 正则匹配：限制表达式长度、复用编译结果，并通过带超时检查的 CharSequence 兜底 ReDoS */
    private static boolean regexMatches(String input, String regex) {
        if (regex.length() > MAX_REGEX_LENGTH) {
            throw new ExpressionException("正则表达式长度超过上限 " + MAX_REGEX_LENGTH);
        }
        Pattern pattern;
        try {
            pattern = REGEX_CACHE.get(regex, Pattern::compile);
        } catch (Exception e) {
            throw new ExpressionException("正则表达式无效：" + regex);
        }
        long deadline = System.nanoTime() + REGEX_TIMEOUT_NANOS;
        try {
            return pattern.matcher(new BoundedCharSequence(input, deadline)).matches();
        } catch (RegexTimeoutException e) {
            throw new ExpressionException("正则表达式执行超时，请简化匹配规则");
        }
    }

    /** 匹配超时信号，阻止正则回溯继续消耗 CPU */
    private static final class RegexTimeoutException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        RegexTimeoutException() {
            super("regex timeout", null, false, false);
        }
    }

    /** 带超时与中断检查的字符序列：正则回溯过程中定期调用 charAt 时触发超时 */
    private static final class BoundedCharSequence implements CharSequence {
        private final String source;
        private final long deadline;

        BoundedCharSequence(String source, long deadline) {
            this.source = source;
            this.deadline = deadline;
        }

        @Override
        public int length() {
            return source.length();
        }

        @Override
        public char charAt(int index) {
            if (Thread.currentThread().isInterrupted() || System.nanoTime() > deadline) {
                throw new RegexTimeoutException();
            }
            return source.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new BoundedCharSequence(source.substring(start, end), deadline);
        }

        @Override
        public String toString() {
            return source;
        }
    }

    private static void requireArgs(String name, List<Object> args, int count) {
        if (args.size() != count) {
            throw new ExpressionException("函数 " + name + " 需要 " + count + " 个参数");
        }
    }

    // ---------------- 值处理 ----------------

    private static String str(Object v) {
        return String.valueOf(v);
    }

    public static boolean truthy(Object v) {
        if (v == null) {
            return false;
        }
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        if (v instanceof BigDecimal) {
            return ((BigDecimal) v).compareTo(BigDecimal.ZERO) != 0;
        }
        if (v instanceof Number) {
            return new BigDecimal(v.toString()).compareTo(BigDecimal.ZERO) != 0;
        }
        String s = String.valueOf(v).trim();
        if (s.isEmpty()) {
            return false;
        }
        return "TRUE".equalsIgnoreCase(s) || "1".equals(s) || "Y".equalsIgnoreCase(s) || "YES".equalsIgnoreCase(s)
                || !("FALSE".equalsIgnoreCase(s) || "0".equals(s) || "N".equalsIgnoreCase(s) || "NO".equalsIgnoreCase(s));
    }

    public static BigDecimal number(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof BigDecimal) {
            return (BigDecimal) v;
        }
        if (v instanceof Number) {
            return new BigDecimal(v.toString());
        }
        if (v instanceof Boolean) {
            return ((Boolean) v) ? BigDecimal.ONE : BigDecimal.ZERO;
        }
        String s = String.valueOf(v).trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Object arithmetic(String op, Object a, Object b) {
        BigDecimal x = number(a);
        BigDecimal y = number(b);
        if (x == null || y == null) {
            return null;
        }
        switch (op) {
            case "+":
                return x.add(y);
            case "-":
                return x.subtract(y);
            case "*":
                return x.multiply(y);
            case "/":
                if (y.compareTo(BigDecimal.ZERO) == 0) {
                    return null;
                }
                return x.divide(y, 10, RoundingMode.HALF_UP);
            case "%":
                if (y.compareTo(BigDecimal.ZERO) == 0) {
                    return null;
                }
                return x.remainder(y);
            default:
                throw new ExpressionException("不支持的运算符：" + op);
        }
    }

    private static Object compareValues(String op, Object a, Object b) {
        if (a == null || b == null) {
            boolean bothNull = a == null && b == null;
            if ("=".equals(op) || "==".equals(op)) {
                return bothNull;
            }
            if ("!=".equals(op) || "<>".equals(op)) {
                return !bothNull;
            }
            return Boolean.FALSE;
        }
        BigDecimal x = number(a);
        BigDecimal y = number(b);
        int cmp = (x != null && y != null) ? x.compareTo(y) : str(a).compareTo(str(b));
        switch (op) {
            case "=":
            case "==":
                return cmp == 0;
            case "!=":
            case "<>":
                return cmp != 0;
            case ">":
                return cmp > 0;
            case ">=":
                return cmp >= 0;
            case "<":
                return cmp < 0;
            case "<=":
                return cmp <= 0;
            default:
                throw new ExpressionException("不支持的比较符：" + op);
        }
    }
}
