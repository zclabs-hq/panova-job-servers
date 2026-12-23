/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JobNativeManagementEnumTest {

    @Test
    void clearStrategyRetainsAllNineNativeValuesAndLimits() {
        assertEquals(1, JobLogClearStrategy.fromNativeValue(1).getAgeAmount());
        assertEquals(3, JobLogClearStrategy.fromNativeValue(2).getAgeAmount());
        assertEquals(6, JobLogClearStrategy.fromNativeValue(3).getAgeAmount());
        assertEquals(JobLogClearStrategy.AgeUnit.YEARS,
            JobLogClearStrategy.fromNativeValue(4).getAgeUnit());
        assertEquals(1000, JobLogClearStrategy.fromNativeValue(5).getKeepCount());
        assertEquals(10000, JobLogClearStrategy.fromNativeValue(6).getKeepCount());
        assertEquals(30000, JobLogClearStrategy.fromNativeValue(7).getKeepCount());
        assertEquals(100000, JobLogClearStrategy.fromNativeValue(8).getKeepCount());
        assertEquals(JobLogClearStrategy.ALL, JobLogClearStrategy.fromNativeValue(9));
        assertThrows(IllegalArgumentException.class, () -> JobLogClearStrategy.fromNativeValue(10));
    }

    @Test
    void nonzeroExecutorAddressTypeKeepsNativeManualBranch() {
        assertEquals(JobExecutorAddressMode.AUTOMATIC, JobExecutorAddressMode.fromNativeValue(0));
        assertEquals(JobExecutorAddressMode.MANUAL, JobExecutorAddressMode.fromNativeValue(1));
        assertEquals(JobExecutorAddressMode.MANUAL, JobExecutorAddressMode.fromNativeValue(2));
    }
}
