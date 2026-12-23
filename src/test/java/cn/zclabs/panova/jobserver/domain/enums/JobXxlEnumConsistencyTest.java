/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.domain.enums;

import com.xxl.job.core.constant.ExecutorBlockStrategyEnum;
import com.xxl.job.core.context.XxlJobContext;
import com.xxl.job.core.glue.GlueTypeEnum;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 导出给前端的任务枚举与 XXL-JOB 保持一致，升级 XXL-JOB 后常量有增减时这里失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobXxlEnumConsistencyTest {

    @Test
    void blockStrategyMatchesXxlJob() {
        assertThat(Arrays.stream(JobBlockStrategy.values()).map(Enum::name))
            .containsExactlyElementsOf(Arrays.stream(ExecutorBlockStrategyEnum.values()).map(Enum::name).toList());
    }

    @Test
    void glueTypeMatchesXxlJob() {
        assertThat(Arrays.stream(JobGlueType.values()).map(Enum::name))
            .containsExactlyElementsOf(Arrays.stream(GlueTypeEnum.values()).map(Enum::name).toList());
    }

    @Test
    void handleCodeMatchesXxlJob() {
        assertThat(JobHandleCode.SUCCESS.getCode()).isEqualTo(XxlJobContext.HANDLE_CODE_SUCCESS);
        assertThat(JobHandleCode.FAIL.getCode()).isEqualTo(XxlJobContext.HANDLE_CODE_FAIL);
        assertThat(JobHandleCode.TIMEOUT.getCode()).isEqualTo(XxlJobContext.HANDLE_CODE_TIMEOUT);
        assertThat(JobHandleCode.PENDING.getCode()).isZero();
    }
}
