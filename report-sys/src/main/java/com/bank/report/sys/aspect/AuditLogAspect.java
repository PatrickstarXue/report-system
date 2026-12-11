package com.bank.report.sys.aspect;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.sys.entity.SysAuditLog;
import com.bank.report.sys.interceptor.AuthInterceptor;
import com.bank.report.sys.service.SysAuditService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 操作审计切面：记录操作人、IP、耗时、结果与请求参数（脱敏）
 */
@Aspect
@Component
public class AuditLogAspect {

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SysAuditService auditService;

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        long start = System.currentTimeMillis();
        SysAuditLog log = new SysAuditLog();
        log.setModule(auditLog.module());
        log.setOperation(auditLog.operation());
        log.setOpType(auditLog.type());
        log.setMethod(joinPoint.getSignature().toShortString());
        log.setSuccess(1);

        LoginUser user = UserContext.get();
        if (user != null) {
            log.setUserId(user.getUserId());
            log.setUsername(user.getUsername());
            log.setOrgId(user.getOrgId());
        }

        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            HttpServletRequest request = attributes.getRequest();
            log.setIp(AuthInterceptor.clientIp(request));
            log.setUserAgent(truncate(request.getHeader("User-Agent"), 500));
        }

        if (auditLog.recordParams()) {
            log.setParams(truncate(buildParams(joinPoint), 3900));
        }

        try {
            Object result = joinPoint.proceed();
            return result;
        } catch (Throwable e) {
            log.setSuccess(0);
            log.setErrorMsg(truncate(e.getMessage(), 1900));
            throw e;
        } finally {
            log.setCostMs(System.currentTimeMillis() - start);
            try {
                auditService.record(log);
            } catch (Exception ignored) {
                // 审计日志写入失败不得影响主业务流程，生产环境应接入告警
            }
        }
    }

    private String buildParams(ProceedingJoinPoint joinPoint) {
        Object[] args = joinPoint.getArgs();
        if (args == null || args.length == 0) {
            return "";
        }
        String[] names = ((org.aspectj.lang.reflect.MethodSignature) joinPoint.getSignature())
                .getParameterNames();
        Map<String, Object> params = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg == null || arg instanceof HttpServletRequest || arg instanceof javax.servlet.http.HttpServletResponse) {
                continue;
            }
            String name = names != null && i < names.length ? names[i] : "arg" + i;
            if (sensitive(name)) {
                params.put(name, "******");
            } else {
                // 按字段名递归脱敏整个 DTO：即使参数名是 request，内部 password/idCard 等也会被掩码
                params.put(name, objectMapper.valueToTree(maskNode(objectMapper.valueToTree(arg))));
            }
        }
        try {
            return objectMapper.writeValueAsString(params);
        } catch (Exception e) {
            return "";
        }
    }

    /** 敏感字段名（大小写不敏感，子串匹配） */
    private static final String[] SENSITIVE_FIELDS = {"password", "idcard", "token", "secret", "idcodecipher", "email", "mobile", "phone"};

    /** 递归遍历 JSON 树，按字段名脱敏（含嵌套对象与数组） */
    private com.fasterxml.jackson.databind.JsonNode maskNode(com.fasterxml.jackson.databind.JsonNode node) {
        if (node == null || node.isNull()) return node;
        if (node.isObject()) {
            com.fasterxml.jackson.databind.node.ObjectNode obj = (com.fasterxml.jackson.databind.node.ObjectNode) node;
            java.util.Iterator<Map.Entry<String, com.fasterxml.jackson.databind.JsonNode>> it = obj.fields();
            while (it.hasNext()) {
                Map.Entry<String, com.fasterxml.jackson.databind.JsonNode> e = it.next();
                if (isSensitiveField(e.getKey())) {
                    e.setValue(obj.textNode("******"));
                } else {
                    maskNode(e.getValue());
                }
            }
        } else if (node.isArray()) {
            for (com.fasterxml.jackson.databind.JsonNode child : node) maskNode(child);
        }
        return node;
    }

    private boolean isSensitiveField(String fieldName) {
        if (!StringUtils.hasText(fieldName)) return false;
        String lower = fieldName.toLowerCase(Locale.ROOT);
        for (String f : SENSITIVE_FIELDS) if (lower.contains(f)) return true;
        return false;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private boolean sensitive(String name) {
        if (!StringUtils.hasText(name)) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("password") || lower.contains("idcard") || lower.contains("token") || lower.contains("secret");
    }
}
