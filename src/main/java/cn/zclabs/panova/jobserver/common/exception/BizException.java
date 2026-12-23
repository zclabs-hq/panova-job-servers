/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.common.exception;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import lombok.Getter;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.util.Arrays;

/**
 * 调度服务业务异常，保存状态码、消息键和格式化参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Getter
public class BizException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = -4731092836042038828L;

    /**
     * 业务状态码
     */
    private final int code;

    /**
     * 业务状态码枚举
     */
    private final ResultCode resultCode;

    /**
     * 本地化消息键
     */
    private final String messageKey;

    /**
     * 格式化参数副本
     */
    private final Object[] messageArgs;

    /**
     * 内部构造业务异常实例
     *
     * @param resultCode  业务状态码
     * @param messageKey  本地化消息键
     * @param messageArgs 格式化参数
     * @param cause       底层异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private BizException(ResultCode resultCode, String messageKey, Object[] messageArgs, Throwable cause) {
        super(buildMessage(resultCode, messageKey, messageArgs), cause);
        this.code = resultCode.getCode();
        this.resultCode = resultCode;
        this.messageKey = messageKey;
        this.messageArgs = messageArgs == null ? new Object[0] : messageArgs.clone();
    }

    /**
     * 按状态码构造业务异常
     *
     * @param resultCode 业务状态码
     * @return {@link BizException} 异常实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static BizException of(ResultCode resultCode) {
        return new BizException(resultCode, resultCode.getMessageKey(), null, null);
    }

    /**
     * 按国际化键构造业务异常
     *
     * @param messageKey 消息键
     * @param args       格式化参数
     * @return {@link BizException} 异常实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static BizException i18n(String messageKey, Object... args) {
        return new BizException(ResultCode.BAD_REQUEST, messageKey, args, null);
    }

    /**
     * 按状态码与国际化键构造业务异常
     *
     * @param resultCode 状态码
     * @param messageKey 消息键
     * @param args       格式化参数
     * @return {@link BizException} 异常实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static BizException i18n(ResultCode resultCode, String messageKey, Object... args) {
        return new BizException(resultCode, messageKey, args, null);
    }

    /**
     * 返回格式化参数副本
     *
     * @return {@link Object} 参数数组副本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public Object[] getMessageArgs() {
        return messageArgs.clone();
    }

    /**
     * 拼接异常消息文本
     *
     * @param resultCode 状态码
     * @param messageKey 消息键
     * @param args       参数
     * @return {@link String} 异常描述
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private static String buildMessage(ResultCode resultCode, String messageKey, Object[] args) {
        String key = StringUtils.defaultIfBlank(messageKey, resultCode.getMessageKey());
        return ArrayUtils.isEmpty(args) ? key : "%s%s%s".formatted(key, Chars.SPACE, Arrays.toString(args));
    }
}
