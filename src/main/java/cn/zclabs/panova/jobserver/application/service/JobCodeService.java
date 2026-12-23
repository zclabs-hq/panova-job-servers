/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.service;

import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.common.util.JobVersionChecks;
import org.springframework.transaction.annotation.Transactional;
import cn.zclabs.panova.jobserver.application.dto.code.JobCodeSaveDTO;
import cn.zclabs.panova.jobserver.application.guard.JobMarkupGuard;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.controller.vo.code.JobCodeHistoryVO;
import cn.zclabs.panova.jobserver.controller.vo.code.JobCodeVO;
import cn.zclabs.panova.jobserver.domain.entity.JobCodeVersion;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.domain.repository.JobCodeVersionRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobTaskRepository;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import com.xxl.job.core.glue.GlueTypeEnum;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;

/**
 * 当前任务代码与历史版本用例，更新任务和版本写入同一事务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Service
@RequiredArgsConstructor
public class JobCodeService {

    /**
     * 原生代码历史保留的最近版本数
     */
    private static final int HISTORY_LIMIT = 30;

    /**
     * 代码版本备注最少字符数
     */
    private static final int REMARK_MIN_LENGTH = 4;
    /**
     * 代码版本备注最多字符数
     */
    private static final int REMARK_MAX_LENGTH = 100;

    /**
     * 代码历史仓储
     */
    private final JobCodeVersionRepository jobCodeVersionRepository;
    /**
     * 当前任务仓储
     */
    private final JobTaskRepository jobTaskRepository;
    /**
     * 实际任务分组授权
     */
    private final JobResourceAccessGuard jobResourceAccessGuard;

    /**
     * 读取非 BEAN 任务当前代码
     *
     * @param jobId 任务 ID
     * @return {@link JobCodeVO} 当前代码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public JobCodeVO get(int jobId) {
        jobResourceAccessGuard.assertPlatform();
        JobCodeVO code = jobTaskRepository.findGlueVOById(jobId);
        if (code == null) {
            throw BizException.of(ResultCode.NOT_FOUND);
        }
        if (GlueTypeEnum.match(code.glueType()) == GlueTypeEnum.BEAN) {
            throw BizException.i18n("job.management.glue-type-invalid");
        }
        return code;
    }

    /**
     * 读取任务代码历史，仅代码历史权限入口调用
     *
     * @param jobId 任务 ID
     * @return {@link List} 历史版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public List<JobCodeHistoryVO> listHistory(int jobId) {
        jobResourceAccessGuard.assertPlatform();
        requireGlueTask(jobId, false);
        return jobCodeVersionRepository.findVOByJobId(jobId);
    }

    /**
     * 保存源码并新增历史，仅保留最近三十个版本
     *
     * @param jobId 任务 ID
     * @param input 源码和备注
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @Transactional(rollbackFor = Exception.class)
    public void save(int jobId, JobCodeSaveDTO input) {
        // 1. 校验分组权限与版本号，拒绝 BEAN 任务编辑代码
        jobResourceAccessGuard.assertPlatform();
        JobVersionChecks.requireVersion(input.version());
        JobTask task = requireGlueTask(jobId, true);
        JobVersionChecks.assertMatches(task.getVersion(), input.version());
        if (StringUtils.isBlank(input.glueSource())) {
            throw BizException.i18n("job.management.glue-source-required");
        }
        if (input.glueRemark() == null || input.glueRemark().length() < REMARK_MIN_LENGTH
            || input.glueRemark().length() > REMARK_MAX_LENGTH
            || JobMarkupGuard.containsForbiddenMarkup(input.glueRemark())) {
            throw BizException.i18n("job.management.glue-remark-invalid");
        }

        // 2. 按版本号更新任务当前代码，冲突时不写历史记录
        Date now = JobDateUtils.now();
        task.setGlueSource(input.glueSource());
        task.setGlueRemark(input.glueRemark());
        task.setGlueUpdatetime(now);
        task.setUpdateTime(now);
        JobVersionChecks.assertUpdated(jobTaskRepository.updateCode(task));

        // 3. 写入代码历史记录并裁剪到最近三十条
        JobCodeVersion version = new JobCodeVersion();
        version.setJobId(jobId);
        version.setGlueType(task.getGlueType());
        version.setGlueSource(input.glueSource());
        version.setGlueRemark(input.glueRemark());
        version.setAddTime(now);
        version.setUpdateTime(now);
        if (!jobCodeVersionRepository.save(version)) {
            throw BizException.i18n("job.management.save-failed");
        }
        jobCodeVersionRepository.removeOld(jobId, HISTORY_LIMIT);
    }

    /**
     * 删除任务时清理关联代码历史，由上层任务删除事务包裹
     *
     * @param jobId 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    public void removeByTaskId(int jobId) {
        jobCodeVersionRepository.removeByJobId(jobId);
    }

    /**
     * 按真实任务分组鉴权，并拒绝 BEAN 类型的代码编辑
     *
     * @param writable 是否检查 WRITE 范围
     * @param jobId    任务 ID
     * @return {@link JobTask} 可管理代码的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private JobTask requireGlueTask(int jobId, boolean writable) {
        JobTask task = writable ? jobResourceAccessGuard.requireWritableTask(jobId) : jobResourceAccessGuard.requireTask(jobId);
        if (GlueTypeEnum.match(task.getGlueType()) == GlueTypeEnum.BEAN) {
            throw BizException.i18n("job.management.glue-type-invalid");
        }
        return task;
    }
}
