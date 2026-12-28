package com.bank.report.common.exception;

import com.bank.report.common.api.Result;
import com.bank.report.common.api.ResultCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 全局异常处理
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 技术性异常文案特征（P6/E-6）：SQL/驱动/框架堆栈与类名一律不外泄，
     * 命中后统一替换为通用文案，细节只留在服务端日志。
     */
    private static final Pattern TECHNICAL_MESSAGE = Pattern.compile(
            "(?is)(exception|stacktrace|caused by|\\bat [a-z0-9_.$]+\\(|java\\.|javax\\.|jakarta\\.|sun\\.|"
                    + "org\\.springframework|org\\.apache|com\\.bank\\.report|sqlstate|ora-|dmjdbc|"
                    + "syntax error|sql syntax|unknown column|invalid table|select .* from |insert into |update .* set |delete from |"
                    + "无效的表|无效的列|无效的模式|列名.*无效|表或视图不存在|语法分析|第\\s*\\d+\\s*行附近)");

    private static final String GENERIC_ERROR = "操作失败，请稍后重试";

    /** 对外错误文案脱敏：技术细节替换为通用文案 */
    public static String sanitize(String message, String fallback) {
        if (message == null || message.trim().isEmpty()) {
            return fallback;
        }
        String msg = message.trim();
        if (msg.length() > 300 || msg.indexOf('\n') >= 0 || msg.indexOf('\r') >= 0) {
            return fallback;
        }
        if (TECHNICAL_MESSAGE.matcher(msg).find()) {
            return fallback;
        }
        return msg;
    }

    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusinessException(BusinessException e) {
        return Result.fail(e.getCode(), sanitize(e.getMessage(), GENERIC_ERROR));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidException(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ":" + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return Result.fail(ResultCode.PARAM_ERROR, message);
    }

    @ExceptionHandler(BindException.class)
    public Result<Void> handleBindException(BindException e) {
        FieldError error = e.getBindingResult().getFieldError();
        String message = error == null
                ? ResultCode.PARAM_ERROR.getMessage()
                : error.getField() + ":" + error.getDefaultMessage();
        return Result.fail(ResultCode.PARAM_ERROR, message);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> handleConstraintViolation(ConstraintViolationException e) {
        String message = e.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.joining("; "));
        return Result.fail(ResultCode.PARAM_ERROR, message);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingParam(MissingServletRequestParameterException e) {
        return Result.fail(ResultCode.PARAM_ERROR, "缺少参数: " + e.getParameterName());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleUnreadable(HttpMessageNotReadableException e) {
        return Result.fail(ResultCode.PARAM_ERROR, "请求体格式错误");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result<Void> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        // 不回显框架原始异常拼接串，仅保留受支持方法信息
        String supported = e.getSupportedHttpMethods() == null ? ""
                : e.getSupportedHttpMethods().stream().map(Enum::name).collect(Collectors.joining(","));
        return Result.fail(ResultCode.METHOD_NOT_ALLOWED,
                supported.isEmpty() ? "请求方法不支持" : "请求方法不支持，支持的方法: " + supported);
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        log.error("系统异常", e);
        return Result.fail(ResultCode.SYSTEM_ERROR, ResultCode.SYSTEM_ERROR.getMessage());
    }
}
