/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.i18n;

import cn.zclabs.panova.jobserver.common.exception.BizException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.i18n.LocaleContextHolder;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * 调度端轻量国际化消息读取工具，按请求语言或固定日志语言读取本地资源文件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ServerI18nUtils {

    /**
     * 后台日志与调度内核固定使用的中文语言环境
     */
    public static final Locale LOG_LOCALE = Locale.SIMPLIFIED_CHINESE;

    /**
     * 调度端消息资源基础路径
     */
    private static final String BUNDLE_NAME = "job-i18n/messages";

    /**
     * 按当前请求上下文语言翻译业务异常
     *
     * @param ex 业务异常
     * @return {@link String} 本地化文案
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String getMessage(BizException ex) {
        return getMessage(ex.getMessageKey(), LocaleContextHolder.getLocale(), ex.getMessageArgs());
    }

    /**
     * 按指定语言和业务异常翻译文案
     *
     * @param ex     业务异常
     * @param locale 目标语言
     * @return {@link String} 本地化文案
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String getMessage(BizException ex, Locale locale) {
        return getMessage(ex.getMessageKey(), locale, ex.getMessageArgs());
    }

    /**
     * 按当前请求上下文语言读取消息模板并格式化
     *
     * @param key  消息键
     * @param args 格式化参数
     * @return {@link String} 本地化文案，键缺失时回退键名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String getMessage(String key, Object... args) {
        return getMessage(key, LocaleContextHolder.getLocale(), args);
    }

    /**
     * 按目标语言读取消息模板并格式化
     *
     * @param key    消息键
     * @param locale 目标语言
     * @param args   格式化参数
     * @return {@link String} 本地化文案，键缺失时回退键名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String getMessage(String key, Locale locale, Object... args) {
        if (StringUtils.isBlank(key)) {
            return "";
        }
        Locale target = Locale.ENGLISH.getLanguage().equals(locale.getLanguage())
            ? Locale.US
            : Locale.SIMPLIFIED_CHINESE;
        try {
            ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE_NAME, target);
            String pattern = bundle.getString(key);
            if (args == null || args.length == 0) {
                return pattern;
            }
            return new MessageFormat(pattern, target).format(args);
        } catch (MissingResourceException ex) {
            return key;
        }
    }
}
