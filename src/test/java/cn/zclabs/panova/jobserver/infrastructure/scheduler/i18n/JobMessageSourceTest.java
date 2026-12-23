/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.Locale;

class JobMessageSourceTest {

    @Test
    void readsLogLocaleMessagesWithoutFreemarker() {
        assertEquals("无", JobMessageSource.getString("schedule_type_none"));
    }

    @Test
    void localesShareTheSameKeys() {
        assertEquals(JobMessageSource.loadMessages(Locale.SIMPLIFIED_CHINESE).stringPropertyNames(),
            JobMessageSource.loadMessages(Locale.US).stringPropertyNames());
    }

    @Test
    void executorDisplayMessagesHaveBothTranslationsAndUseTheLogLanguage() {
        assertEquals("执行器地址路由失败", JobMessageSource.getString("jobconf_route_failed"));
        assertEquals("Executor address routing failed",
            JobMessageSource.loadMessages(Locale.US).getProperty("jobconf_route_failed"));
        assertEquals("响应说明", JobMessageSource.getString("jobconf_response_message"));
    }
}
