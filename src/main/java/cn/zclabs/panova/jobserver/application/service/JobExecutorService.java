/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.service;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import cn.zclabs.panova.jobserver.common.core.RPage;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.common.util.JobVersionChecks;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import cn.zclabs.panova.jobserver.application.assembler.JobExecutorCommandAssembler;
import cn.zclabs.panova.jobserver.application.dto.common.JobVersionDTO;
import cn.zclabs.panova.jobserver.application.dto.executor.JobExecutorQueryDTO;
import cn.zclabs.panova.jobserver.application.dto.executor.JobExecutorSaveDTO;
import cn.zclabs.panova.jobserver.application.guard.JobMarkupGuard;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.controller.vo.executor.JobExecutorVO;
import cn.zclabs.panova.jobserver.domain.entity.JobExecutor;
import cn.zclabs.panova.jobserver.domain.enums.JobExecutorAddressMode;
import cn.zclabs.panova.jobserver.domain.repository.JobExecutorRepository;
import cn.zclabs.panova.jobserver.domain.repository.JobRegistryRepository;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.time.JobDateUtils;
import com.xxl.tool.http.HttpTool;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 执行器分组与注册地址管理，普通用户只读取授权分组
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Service
@RequiredArgsConstructor
public class JobExecutorService {

    /**
     * 执行器标识最少字符数，沿用原生分组校验
     */
    private static final int APP_NAME_MIN_LENGTH = 4;
    /**
     * 执行器标识最多字符数，沿用原生分组校验
     */
    private static final int APP_NAME_MAX_LENGTH = 64;
    /**
     * 创建或更新执行器分组时要求的通信令牌最少字符数
     */
    private static final int ACCESS_TOKEN_MIN_LENGTH = 32;
    /**
     * 通信令牌最多字符数，与 access_token 列宽一致
     */
    private static final int ACCESS_TOKEN_MAX_LENGTH = 255;

    /**
     * 执行器分组仓储
     */
    private final JobExecutorRepository jobExecutorRepository;
    /**
     * 执行器在线注册节点
     */
    private final JobRegistryRepository jobRegistryRepository;
    /**
     * 分组授权和删除约束
     */
    private final JobResourceAccessGuard jobResourceAccessGuard;
    /**
     * 请求到写模型的映射
     */
    private final JobExecutorCommandAssembler jobExecutorCommandAssembler;

    /**
     * 只列出当前平台用户明确获授权的分组
     *
     * @return {@link List} 分组列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public List<JobExecutorVO> list() {
        jobResourceAccessGuard.assertPlatform();
        return jobExecutorRepository.findAllVO(null);
    }

    /**
     * 按 READ 范围分页查询执行器
     *
     * @param query 分页筛选条件
     * @return {@link RPage} 分组页面
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public RPage<JobExecutorVO> page(JobExecutorQueryDTO query) {
        jobResourceAccessGuard.assertPlatform();
        return jobExecutorRepository.findPage(query);
    }

    /**
     * 按 READ 范围读取单个执行器分组详情
     *
     * @param id 分组 ID
     * @return {@link JobExecutorVO} 执行器分组详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public JobExecutorVO get(int id) {
        jobResourceAccessGuard.assertPlatform();
        JobExecutorVO group = jobExecutorRepository.findVOById(id);
        if (group == null) {
            throw BizException.of(ResultCode.NOT_FOUND);
        }
        return group;
    }

    /**
     * 保存新的执行器分组
     *
     * @param input 分组配置
     * @return {@code int} 生成的执行器分组 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Transactional(rollbackFor = Exception.class)
    public int create(JobExecutorSaveDTO input) {
        // 1. 校验分组字段与全局唯一应用名
        jobResourceAccessGuard.assertPlatform();
        JobExecutor group = jobExecutorCommandAssembler.toExecutor(input);
        validate(group);
        if (JobDataScopeHolder.callUnscoped(() -> jobExecutorRepository.findByAppName(group.getAppName())) != null) {
            throw BizException.i18n("job.management.group-appname-duplicate");
        }

        // 2. 保存分组并复查 WRITE 范围，并发重名由数据库唯一约束拦截
        group.setUpdateTime(JobDateUtils.now());
        try {
            if (!jobExecutorRepository.save(group)) {
                throw BizException.i18n("job.management.save-failed");
            }
        } catch (DuplicateKeyException ex) {
            throw BizException.i18n("job.management.group-appname-duplicate");
        }
        jobResourceAccessGuard.requireWritableGroup(group.getId());
        return group.getId();
    }

    /**
     * 手动地址按请求保存；自动注册类型按当前在线节点刷新地址
     *
     * @param id    分组 ID
     * @param input 分组配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Transactional(rollbackFor = Exception.class)
    public void update(int id, JobExecutorSaveDTO input) {
        // 1. 校验原分组的 WRITE 范围与版本号，应用名保持库中原值
        jobResourceAccessGuard.assertPlatform();
        int expectedVersion = JobVersionChecks.requireVersion(input.version());
        JobExecutor existing = jobResourceAccessGuard.requireWritableGroup(id);
        JobVersionChecks.assertMatches(existing.getVersion(), expectedVersion);
        JobExecutor group = jobExecutorCommandAssembler.toExecutor(input);
        group.setId(id);
        group.setAppName(existing.getAppName());
        group.setVersion(expectedVersion);
        // 令牌原文不回显给浏览器，编辑时留空表示沿用原令牌
        if (StringUtils.isBlank(group.getAccessToken())) {
            group.setAccessToken(existing.getAccessToken());
        }
        validate(group);

        // 2. 自动注册地址从在线心跳汇总，手动地址保持请求值
        if (JobExecutorAddressMode.fromNativeValue(group.getAddressType()) == JobExecutorAddressMode.AUTOMATIC) {
            List<String> addresses = jobRegistryRepository.findOnlineAddresses(group.getAppName());
            group.setAddressList(addresses.isEmpty() ? null : String.join(Chars.COMMA, addresses));
        }

        // 3. 按版本号更新后复查 WRITE 范围
        group.setUpdateTime(JobDateUtils.now());
        JobVersionChecks.assertUpdated(jobExecutorRepository.update(group));
        jobResourceAccessGuard.requireWritableGroup(id);
    }

    /**
     * 沿用有任务或仅剩一个分组时不可删除的约束，并清理注册地址
     *
     * @param id    分组 ID
     * @param input 版本号参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void remove(int id, JobVersionDTO input) {
        // 1. 校验平台上下文和版本号，记录不存在时直接返回
        jobResourceAccessGuard.assertPlatform();
        int expectedVersion = JobVersionChecks.requireVersion(input.version());
        JobExecutor group = JobDataScopeHolder.callWithWriteRules(() -> jobExecutorRepository.findById(id));
        if (group == null) {
            return;
        }
        JobVersionChecks.assertMatches(group.getVersion(), expectedVersion);
        jobResourceAccessGuard.assertGroupDeletionAllowed(id);

        // 2. 按版本号删除分组，再清理在线注册记录
        JobVersionChecks.assertUpdated(jobExecutorRepository.remove(id, expectedVersion));
        jobRegistryRepository.removeByAppName(group.getAppName());
    }

    /**
     * 校验执行器分组的标识、名称、通信令牌和地址，令牌采用本系统的长度限制
     *
     * @param group 分组写模型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static void validate(JobExecutor group) {
        // 1. 校验执行器标识、名称和通信令牌格式
        if (group.getAppName() == null || group.getAppName().length() < APP_NAME_MIN_LENGTH
            || group.getAppName().length() > APP_NAME_MAX_LENGTH
            || JobMarkupGuard.containsForbiddenMarkup(group.getAppName())) {
            throw BizException.i18n("job.management.group-appname-invalid");
        }
        if (StringUtils.isBlank(group.getName())
            || JobMarkupGuard.containsForbiddenMarkup(group.getName())) {
            throw BizException.i18n("job.management.group-name-invalid");
        }
        String token = group.getAccessToken();
        if (token == null || token.length() < ACCESS_TOKEN_MIN_LENGTH || token.length() > ACCESS_TOKEN_MAX_LENGTH
            || token.chars().anyMatch(Character::isWhitespace) || JobMarkupGuard.containsForbiddenMarkup(token)) {
            throw BizException.i18n("job.management.group-token-invalid");
        }

        // 2. 手动录入模式下逐条校验 HTTP/HTTPS 地址格式
        if (JobExecutorAddressMode.fromNativeValue(group.getAddressType()) == JobExecutorAddressMode.MANUAL) {
            if (StringUtils.isBlank(group.getAddressList())
                || JobMarkupGuard.containsForbiddenMarkup(group.getAddressList())) {
                throw BizException.i18n("job.management.group-address-invalid");
            }
            for (String address : group.getAddressList().split(Chars.COMMA, -1)) {
                if (address.isBlank() || !(HttpTool.isHttp(address) || HttpTool.isHttps(address))) {
                    throw BizException.i18n("job.management.group-address-invalid");
                }
            }
        }
    }
}
