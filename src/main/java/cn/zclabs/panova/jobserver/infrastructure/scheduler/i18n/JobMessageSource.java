/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n;

import cn.zclabs.panova.jobserver.infrastructure.i18n.ServerI18nUtils;
import com.xxl.job.core.constant.ExecutorBlockStrategyEnum;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;

/**
 * 为调度日志、枚举和邮件告警读取原生消息，不依赖页面模板
 * <p>
 * 这些文案在调度线程里生成后写库或发出，没有请求语言，与其他日志一样使用 {@link ServerI18nUtils#LOG_LOCALE}
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Component
public class JobMessageSource {

    /**
     * 日志语言对应的消息
     */
    private static final Properties MESSAGES = loadMessages(ServerI18nUtils.LOG_LOCALE);

    /**
     * 初始化官方 Core 的阻塞策略显示名
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @PostConstruct
    public void initializeCoreTitles() {
        for (ExecutorBlockStrategyEnum item : ExecutorBlockStrategyEnum.values()) {
            item.setTitle(getString("jobconf_block_".concat(item.name())));
        }
    }

    /**
     * 读取日志语言的消息
     *
     * @param key 消息键
     * @return {@link String} 消息内容，键不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String getString(String key) {
        return MESSAGES.getProperty(key);
    }

    /**
     * 按语言装载消息文件，文件名后缀与 {@link Locale#toString()} 一致，如 zh_CN、en_US
     *
     * @param locale 消息语言
     * @return {@link Properties} 对应消息属性
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    static Properties loadMessages(Locale locale) {
        String path = "job-i18n/message_%s.properties".formatted(locale);
        try (InputStream input = JobMessageSource.class.getClassLoader().getResourceAsStream(path)) {
            if (input == null) {
                throw new IllegalStateException("任务调度消息文件缺失：%s".formatted(path));
            }
            Properties properties = new Properties();
            properties.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            return properties;
        } catch (IOException ex) {
            throw new IllegalStateException("任务调度消息文件读取失败：%s".formatted(path), ex);
        }
    }
}
