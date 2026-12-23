/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.time;

import static org.junit.jupiter.api.Assertions.assertEquals;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.type.strategy.CronScheduleType;
import java.time.Instant;
import java.util.Date;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;

class JobDateUtilsTest {

    @Test
    void cronKeepsShanghaiOneAmWhenJvmUsesUtc() throws Exception {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            JobTaskDO task = new JobTaskDO();
            task.setScheduleConf("0 0 1 * * ?");
            Date next = new CronScheduleType().generateNextTriggerTime(task,
                    Date.from(Instant.parse("2026-09-29T00:00:00Z")));
            assertEquals(Instant.parse("2026-09-29T17:00:00Z"), next.toInstant());
            assertEquals("2026-09-30 01:00:00", JobDateUtils.formatDateTime(next));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    void dayAndMonthBoundariesUseShanghaiCalendar() {
        Date now = Date.from(Instant.parse("2026-09-29T18:30:00Z"));
        assertEquals("2026-09-30", JobDateUtils.formatDate(now));
        assertEquals(Instant.parse("2026-09-29T16:00:00Z"), JobDateUtils.startOfDay(now).toInstant());
        assertEquals("2026-10-30 02:30:00", JobDateUtils.formatDateTime(JobDateUtils.addMonths(now, 1)));
    }
}
