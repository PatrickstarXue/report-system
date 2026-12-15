package com.bank.report.system.validation.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 校验表达式引擎守卫用例。
 * 语义：表达式描述「不通过」条件，test 返回 true 表示命中违规。
 */
class ExpressionEvaluatorTest {

    private static Map<String, Object> vars() {
        Map<String, Object> m = new HashMap<>();
        m.put("AMT", new BigDecimal("100"));
        m.put("NAME", "abc");
        m.put("EMPTY", null);
        m.put("FLAG", Boolean.TRUE);
        return m;
    }

    @Test
    @DisplayName("比较/逻辑/函数：命中违规返回 true")
    void hitReturnsTrue() {
        String[] expressions = {
                "1 > 0",
                "AMT >= 100",
                "IS_NULL(EMPTY)",
                "COALESCE(EMPTY, 'x') = 'x'",
                "UPPER(NAME) = 'ABC'",
                "LEN(TRIM('  abc  ')) = 3",
                "CONTAINS(NAME, 'b')",
                "REGEX(NAME, '[a-z]+')",
                "ROUND(AMT, 2) = 100.00",
                "ABS(-5) > 4",
                "AMT % 2 = 0",
                "(AMT > 50 AND NAME != 'X') OR FALSE",
                "!FALSE AND TRUE",
                "NULL = NULL",
                "NUM('12.5') + 1 > 13",
                "1 / 0 = NULL",
                "TRUE",
                "FLAG",
                "'中文' = '中文'",
                "  amt   >=   100  "
        };
        for (String expr : expressions) {
            assertTrue(ExpressionEvaluator.test(expr, vars()), "表达式应命中: " + expr);
        }
    }

    @Test
    @DisplayName("未命中违规返回 false")
    void missReturnsFalse() {
        assertFalse(ExpressionEvaluator.test("AMT > 100", vars()));
        assertFalse(ExpressionEvaluator.test("NOT_NULL(EMPTY)", vars()));
        assertFalse(ExpressionEvaluator.test("FALSE", vars()));
        assertFalse(ExpressionEvaluator.test("1 + 2 * 3 = 9", vars()));
    }

    @Test
    @DisplayName("运算符优先级：乘除先于加减")
    void operatorPrecedence() {
        assertTrue(ExpressionEvaluator.test("1 + 2 * 3 = 7", vars()));
        assertFalse(ExpressionEvaluator.test("1 + 2 * 3 = 9", vars()));
    }

    @Test
    @DisplayName("聚合函数在行级规则中被拒绝")
    void aggregateFunctionRejected() {
        assertThrows(ExpressionEvaluator.ExpressionException.class,
                () -> ExpressionEvaluator.test("SUM(AMT) > 0", vars()));
    }

    @Test
    @DisplayName("非法输入抛出表达式异常")
    void illegalInputThrows() {
        assertThrows(ExpressionEvaluator.ExpressionException.class,
                () -> ExpressionEvaluator.test("AMT @ 1", vars()));
        assertThrows(ExpressionEvaluator.ExpressionException.class,
                () -> ExpressionEvaluator.test("'unterminated", vars()));
        assertThrows(ExpressionEvaluator.ExpressionException.class,
                () -> ExpressionEvaluator.test("AMT + UNKNOWN", vars()));
        assertThrows(ExpressionEvaluator.ExpressionException.class,
                () -> ExpressionEvaluator.test("   ", vars()));
        assertThrows(ExpressionEvaluator.ExpressionException.class,
                () -> ExpressionEvaluator.test(null, vars()));
    }

    @Test
    @DisplayName("宽松 truthy：非 FALSE/0/N/NO 的字符串视为 true")
    void truthySemantics() {
        assertTrue(ExpressionEvaluator.truthy("YES"));
        assertTrue(ExpressionEvaluator.truthy("1"));
        assertTrue(ExpressionEvaluator.truthy("someValue"));
        assertFalse(ExpressionEvaluator.truthy("FALSE"));
        assertFalse(ExpressionEvaluator.truthy("0"));
        assertFalse(ExpressionEvaluator.truthy("N"));
        assertFalse(ExpressionEvaluator.truthy("NO"));
        assertFalse(ExpressionEvaluator.truthy(""));
        assertFalse(ExpressionEvaluator.truthy(null));
        assertFalse(ExpressionEvaluator.truthy(BigDecimal.ZERO));
        assertTrue(ExpressionEvaluator.truthy(new BigDecimal("0.01")));
    }

    @Test
    @DisplayName("number：非数字字符串返回 null，布尔转 0/1")
    void numberConversion() {
        assertNull(ExpressionEvaluator.number("abc"));
        assertNull(ExpressionEvaluator.number(null));
        assertEquals(0, BigDecimal.ZERO.compareTo(ExpressionEvaluator.number(Boolean.FALSE)));
        assertEquals(0, BigDecimal.ONE.compareTo(ExpressionEvaluator.number(Boolean.TRUE)));
        assertEquals(0, new BigDecimal("12.5").compareTo(ExpressionEvaluator.number("12.5")));
    }

    @Test
    @DisplayName("缓存复用：同一表达式重复执行结果稳定")
    void cachedExpressionStable() {
        String expr = "(AMT >= 100 AND UPPER(NAME) = 'ABC') OR IS_NULL(EMPTY)";
        for (int i = 0; i < 20; i++) {
            assertTrue(ExpressionEvaluator.test(expr, vars()));
        }
    }
}
