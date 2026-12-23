/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.assembler;

import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobReadAssemblerTest {

    /**
     * MapStruct 生成的读模型转换
     */
    private final JobReadAssembler assembler = new JobReadAssemblerImpl();

    @Test
    void executorViewParsesTheCurrentAddressList() {
        JobExecutorDO executor = new JobExecutorDO();
        executor.setAddressList("http://node-a:9999,http://node-b:9999");
        assertEquals(List.of("http://node-a:9999", "http://node-b:9999"),
            assembler.toGroup(executor).registryList());

        executor.setAddressList("http://node-c:9999");
        assertEquals(List.of("http://node-c:9999"), assembler.toGroup(executor).registryList());
    }

    @Test
    void executorViewOnlyFlagsWhetherTokenIsSet() {
        JobExecutorDO executor = new JobExecutorDO();
        executor.setAccessToken("secret-token");
        assertTrue(assembler.toGroup(executor).accessTokenFlag());

        executor.setAccessToken(" ");
        assertFalse(assembler.toGroup(executor).accessTokenFlag());
        assertNull(assembler.toGroup(null));
    }

    @Test
    void taskDetailExcludesCodeButGlueDetailKeepsItAndShanghaiDate() {
        JobTaskDO task = new JobTaskDO();
        task.setId(7);
        task.setJobGroup(3);
        task.setName("cleanup");
        task.setGlueSource("private-code");
        task.setAddTime(JobDateUtils.parseDateTime("2026-09-29 12:30:00"));
        task.setTriggerNextTime(1_800_000_000_000L);

        var ordinary = assembler.toJob(task);
        var glue = assembler.toGlue(task);

        assertEquals("2026-09-29 12:30:00", ordinary.addTime());
        assertEquals(1_800_000_000_000L, ordinary.triggerNextTime());
        assertFalse(Arrays.stream(ordinary.getClass().getRecordComponents())
            .anyMatch(component -> component.getName().equals("glueSource")));
        assertEquals("private-code", glue.glueSource());
    }
}
