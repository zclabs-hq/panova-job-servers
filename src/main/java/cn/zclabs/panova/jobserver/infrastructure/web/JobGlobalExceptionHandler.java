/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.web;

import cn.zclabs.panova.jobserver.common.core.R;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.infrastructure.i18n.ServerI18nUtils;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.sql.SQLException;
import java.util.Optional;
import java.util.Set;

/**
 * 调度服务端统一异常处理器，将业务异常与校验异常映射为主应用兼容的响应结构
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Slf4j
@RestControllerAdvice
public class JobGlobalExceptionHandler {

    /**
     * 视为并发冲突的 PostgreSQL SQLSTATE
     */
    private static final Set<String> CONCURRENT_SQL_STATES = Set.of("40001", "40P01", "55P03");

    /**
     * 处理业务异常
     *
     * @param ex 业务异常
     * @return {@link ResponseEntity} 状态码与统一错误体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<R<Void>> handleBizException(BizException ex) {
        int code = ex.getCode();
        HttpStatus status = mapStatus(code);
        String message = ServerI18nUtils.getMessage(ex);
        return ResponseEntity.status(status).body(R.fail(code, message));
    }

    /**
     * 处理请求体校验异常
     *
     * @param ex 校验异常
     * @return {@link ResponseEntity} HTTP 400 错误体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<R<Void>> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        String msg = Optional.ofNullable(ex.getBindingResult().getFieldError())
            .map(DefaultMessageSourceResolvable::getDefaultMessage)
            .orElseGet(() -> ServerI18nUtils.getMessage("common.param-invalid"));
        return ResponseEntity.badRequest().body(R.fail(ResultCode.BAD_REQUEST, msg));
    }

    /**
     * 处理表单或路径参数校验与反序列化异常
     *
     * @param ex 参数或绑定异常
     * @return {@link ResponseEntity} HTTP 400 错误体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @ExceptionHandler({BindException.class, ConstraintViolationException.class,
        HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<R<Void>> handleBadRequest(Exception ex) {
        String msg = ex instanceof ConstraintViolationException violation
            ? violation.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .findFirst()
                .orElseGet(() -> ServerI18nUtils.getMessage("common.param-invalid"))
            : ServerI18nUtils.getMessage("common.param-invalid");
        return ResponseEntity.badRequest().body(R.fail(ResultCode.BAD_REQUEST, msg));
    }

    /**
     * 处理未捕获的服务端异常，将数据库并发冲突、死锁与锁等待异常映射为并发更新提示
     *
     * @param ex 未知异常
     * @return {@link ResponseEntity} 并发冲突或 HTTP 500 错误体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<R<Void>> handleUnexpected(Exception ex) {
        if (isConcurrentFailure(ex)) {
            return handleBizException(BizException.of(ResultCode.CONCURRENT_UPDATE));
        }
        log.error("调度服务未处理异常", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(R.fail(ResultCode.INTERNAL_ERROR, ServerI18nUtils.getMessage("common.internal-error")));
    }

    /**
     * 检查异常链中是否包含 Spring 并发异常或数据库并发冲突 SQLSTATE
     *
     * @param ex 待判定异常
     * @return {@code boolean} 属于并发冲突时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static boolean isConcurrentFailure(Throwable ex) {
        for (Throwable cause : ExceptionUtils.getThrowableList(ex)) {
            if (cause instanceof ConcurrencyFailureException) {
                return true;
            }
            if (cause instanceof SQLException sqlException) {
                SQLException current = sqlException;
                for (int depth = 0; current != null && depth < 16; depth++, current = current.getNextException()) {
                    String state = current.getSQLState();
                    if (state != null && CONCURRENT_SQL_STATES.contains(state)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * 按五位业务码前缀映射 HTTP 状态码
     *
     * @param code 五位业务码
     * @return {@link HttpStatus} HTTP 状态码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static HttpStatus mapStatus(int code) {
        if (code == ResultCode.UNAUTHORIZED.getCode()) {
            return HttpStatus.UNAUTHORIZED;
        }
        if (code / 100 == 403) {
            return HttpStatus.FORBIDDEN;
        }
        if (code == ResultCode.NOT_FOUND.getCode()) {
            return HttpStatus.NOT_FOUND;
        }
        if (code >= 50000) {
            return HttpStatus.INTERNAL_SERVER_ERROR;
        }
        return HttpStatus.BAD_REQUEST;
    }
}
