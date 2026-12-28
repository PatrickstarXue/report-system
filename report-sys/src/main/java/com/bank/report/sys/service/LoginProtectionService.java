package com.bank.report.sys.service;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.sys.config.SecurityProperties;
import com.bank.report.sys.dto.CaptchaVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 登录防护：图形验证码 + IP/账号双维度限流。
 *
 * 验证码与限流计数优先存 Redis（多实例共享），Redis 不可用时降级为进程内存储，
 * 避免缓存故障导致无法登录。
 */
@Service
public class LoginProtectionService {

    private static final Logger log = LoggerFactory.getLogger(LoginProtectionService.class);

    private static final String CAPTCHA_KEY_PREFIX = "auth:captcha:";
    private static final String IP_LIMIT_PREFIX = "auth:limit:ip:";
    private static final String USER_LIMIT_PREFIX = "auth:limit:user:";
    private static final char[] CAPTCHA_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_LOCAL_ENTRIES = 2000;

    static {
        System.setProperty("java.awt.headless", "true");
    }

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    @Autowired
    private SecurityProperties securityProperties;

    private final ConcurrentHashMap<String, CaptchaEntry> localCaptcha = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LocalWindow> localWindows = new ConcurrentHashMap<>();

    /** 生成图形验证码 */
    public CaptchaVO generateCaptcha() {
        if (!securityProperties.isCaptchaEnabled()) {
            return new CaptchaVO(false, null, null, 0);
        }
        StringBuilder code = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            code.append(CAPTCHA_CHARS[RANDOM.nextInt(CAPTCHA_CHARS.length)]);
        }
        String id = UUID.randomUUID().toString().replace("-", "");
        String value = code.toString();
        int expireSeconds = Math.max(30, securityProperties.getCaptchaExpireSeconds());
        boolean storedInRedis = false;
        if (redisTemplate != null) {
            try {
                redisTemplate.opsForValue().set(CAPTCHA_KEY_PREFIX + id, value,
                        expireSeconds, TimeUnit.SECONDS);
                storedInRedis = true;
            } catch (Exception e) {
                log.warn("验证码写入 Redis 失败，降级为本地存储: {}", e.getMessage());
            }
        }
        if (!storedInRedis) {
            cleanupLocalCaptcha();
            localCaptcha.put(id, new CaptchaEntry(value, System.currentTimeMillis() + expireSeconds * 1000L));
        }
        return new CaptchaVO(true, id, renderImage(value), expireSeconds);
    }

    /** 校验并消费验证码（一次性） */
    public boolean verifyCaptcha(String captchaId, String input) {
        if (!StringUtils.hasText(captchaId) || !StringUtils.hasText(input)) {
            return false;
        }
        String expected = takeCaptcha(captchaId.trim());
        return expected != null && expected.equalsIgnoreCase(input.trim());
    }

    /** IP + 账号双维度限流，超限抛 429 */
    public void checkRateLimit(String ip, String username) {
        String ipNorm = StringUtils.hasText(ip) ? ip.trim() : "unknown";
        int ipLimit = Math.max(1, securityProperties.getLoginIpLimit());
        int ipWindow = Math.max(1, securityProperties.getLoginIpWindowSeconds());
        long ipCount = increment(IP_LIMIT_PREFIX + ipNorm, ipWindow);
        if (ipCount > ipLimit) {
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS, "登录尝试过于频繁，请稍后再试");
        }

        String userNorm = StringUtils.hasText(username) ? username.trim().toLowerCase() : "";
        int userLimit = Math.max(1, securityProperties.getLoginUserLimit());
        int userWindow = Math.max(1, securityProperties.getLoginUserWindowSeconds());
        long userCount = increment(USER_LIMIT_PREFIX + userNorm, userWindow);
        if (userCount > userLimit) {
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS, "该账号登录尝试过于频繁，请稍后再试");
        }
    }

    private String takeCaptcha(String captchaId) {
        String key = CAPTCHA_KEY_PREFIX + captchaId;
        if (redisTemplate != null) {
            try {
                String value = redisTemplate.opsForValue().get(key);
                if (value != null) {
                    redisTemplate.delete(key);
                    return value;
                }
            } catch (Exception e) {
                log.warn("验证码读取 Redis 失败，尝试本地存储: {}", e.getMessage());
            }
        }
        CaptchaEntry entry = localCaptcha.remove(captchaId);
        if (entry != null && entry.expireAt >= System.currentTimeMillis()) {
            return entry.value;
        }
        return null;
    }

    private long increment(String key, int windowSeconds) {
        if (redisTemplate != null) {
            try {
                Long count = redisTemplate.opsForValue().increment(key);
                if (count != null && count == 1L) {
                    redisTemplate.expire(key, windowSeconds, TimeUnit.SECONDS);
                }
                return count == null ? 0L : count;
            } catch (Exception e) {
                log.warn("登录限流 Redis 计数失败，降级为本地计数: {}", e.getMessage());
            }
        }
        long now = System.currentTimeMillis();
        if (localWindows.size() > MAX_LOCAL_ENTRIES) {
            cleanupLocalWindows(now);
        }
        LocalWindow window = localWindows.computeIfAbsent(key, k -> new LocalWindow());
        synchronized (window) {
            long windowMs = windowSeconds * 1000L;
            if (now - window.start >= windowMs) {
                window.start = now;
                window.count = 0;
            }
            window.count++;
            return window.count;
        }
    }

    private void cleanupLocalCaptcha() {
        if (localCaptcha.size() <= MAX_LOCAL_ENTRIES) {
            return;
        }
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, CaptchaEntry>> it = localCaptcha.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().expireAt < now) {
                it.remove();
            }
        }
    }

    private void cleanupLocalWindows(long now) {
        Iterator<Map.Entry<String, LocalWindow>> it = localWindows.entrySet().iterator();
        while (it.hasNext()) {
            LocalWindow w = it.next().getValue();
            synchronized (w) {
                if (now - w.start > 3600_000L) {
                    it.remove();
                }
            }
        }
    }

    private String renderImage(String code) {
        int width = 120;
        int height = 42;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(246, 247, 250));
            g.fillRect(0, 0, width, height);

            for (int i = 0; i < 6; i++) {
                g.setColor(new Color(170 + RANDOM.nextInt(60), 180 + RANDOM.nextInt(60),
                        190 + RANDOM.nextInt(55)));
                g.drawLine(RANDOM.nextInt(width), RANDOM.nextInt(height),
                        RANDOM.nextInt(width), RANDOM.nextInt(height));
            }
            for (int i = 0; i < 4; i++) {
                char ch = code.charAt(i);
                int x = 12 + i * 26;
                int y = 29 + RANDOM.nextInt(4) - 2;
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
                g.rotate((RANDOM.nextDouble() - 0.5) * 0.35, x + 8, y - 8);
                g.setColor(new Color(20 + RANDOM.nextInt(90), 30 + RANDOM.nextInt(90),
                        60 + RANDOM.nextInt(100)));
                g.drawString(String.valueOf(ch), x, y);
                g.setTransform(new java.awt.geom.AffineTransform());
            }
            for (int i = 0; i < 30; i++) {
                g.setColor(new Color(120 + RANDOM.nextInt(100), 130 + RANDOM.nextInt(100),
                        150 + RANDOM.nextInt(90)));
                g.fillOval(RANDOM.nextInt(width), RANDOM.nextInt(height), 2, 2);
            }
        } finally {
            g.dispose();
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("验证码图片生成失败", e);
        }
    }

    private static final class CaptchaEntry {
        private final String value;
        private final long expireAt;

        private CaptchaEntry(String value, long expireAt) {
            this.value = value;
            this.expireAt = expireAt;
        }
    }

    private static final class LocalWindow {
        private long start = System.currentTimeMillis();
        private int count;
    }
}
