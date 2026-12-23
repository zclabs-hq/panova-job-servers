/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.typehandler;

import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.Calendar;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证任务专属 Date 转换明确传入上海 Calendar，不依赖 JVM 默认时区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class ShanghaiDateTypeHandlerTest {

    /**
     * 参数写入与结果读取都携带同一时区，时间点不变
     *
     * @throws Exception 模拟 JDBC 失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Test
    void usesShanghaiCalendarForBothDirections() throws Exception {
        ShanghaiDateTypeHandler handler = new ShanghaiDateTypeHandler();
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet result = mock(ResultSet.class);
        Date date = new Date(1_730_393_200_000L);

        handler.setNonNullParameter(statement, 1, date, JdbcType.TIMESTAMP);
        ArgumentCaptor<Calendar> writeCalendar = ArgumentCaptor.forClass(Calendar.class);
        verify(statement).setTimestamp(eq(1), eq(new Timestamp(date.getTime())), writeCalendar.capture());
        assertThat(writeCalendar.getValue().getTimeZone().getID()).isEqualTo("Asia/Shanghai");

        ArgumentCaptor<Calendar> readCalendar = ArgumentCaptor.forClass(Calendar.class);
        when(result.getTimestamp(eq("trigger_time"), any(Calendar.class)))
            .thenReturn(new Timestamp(date.getTime()));
        assertThat(handler.getNullableResult(result, "trigger_time")).hasTime(date.getTime());
        verify(result).getTimestamp(eq("trigger_time"), readCalendar.capture());
        assertThat(readCalendar.getValue().getTimeZone().getID()).isEqualTo("Asia/Shanghai");
    }
}
