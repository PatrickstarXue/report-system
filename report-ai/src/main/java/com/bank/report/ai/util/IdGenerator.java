package com.bank.report.ai.util;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 主键生成器。
 *
 * AI 服务没有引入 MyBatis-Plus（保持轻量），这里自己生成 19 位数字主键，
 * 与其他服务雪花 ID 的长度保持一致，避免后续接入时格式突兀。
 * 结构：13 位毫秒时间戳 + 6 位自增序号（毫秒内回绕）。
 */
public final class IdGenerator {

    private static final AtomicInteger SEQ = new AtomicInteger(0);

    private IdGenerator() {
    }

    public static synchronized String next() {
        long millis = System.currentTimeMillis();
        int seq = SEQ.incrementAndGet() % 1000000;
        return millis + String.format("%06d", seq);
    }
}
