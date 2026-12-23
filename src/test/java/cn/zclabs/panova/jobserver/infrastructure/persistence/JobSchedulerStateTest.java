/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence;

import cn.zclabs.panova.jobserver.application.assembler.JobPersistenceAssemblerImpl;
import cn.zclabs.panova.jobserver.application.assembler.JobReadAssemblerImpl;
import cn.zclabs.panova.jobserver.application.assembler.JobTaskCommandAssemblerImpl;
import cn.zclabs.panova.jobserver.application.dto.task.JobTaskSaveDTO;
import cn.zclabs.panova.jobserver.application.guard.JobResourceAccessGuard;
import cn.zclabs.panova.jobserver.application.guard.JobTaskWriteGuard;
import cn.zclabs.panova.jobserver.application.port.JobDispatchPort;
import cn.zclabs.panova.jobserver.application.service.JobCodeService;
import cn.zclabs.panova.jobserver.application.service.JobExecutionService;
import cn.zclabs.panova.jobserver.application.service.JobTaskService;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.domain.entity.JobTask;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutionMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutorMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobRegistryMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobScheduleUpdateParam;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobTaskMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.repository.JobTaskRepositoryImpl;
import cn.zclabs.panova.jobserver.infrastructure.persistence.typehandler.ShanghaiDateTypeHandler;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobScheduleCalculator;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.JobSchedulerLifecycle;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.complete.JobCompleter;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.protocol.JobAdminJobBizImpl;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobCompletionManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.thread.JobTriggerPoolManager;
import cn.zclabs.panova.jobserver.infrastructure.scheduler.trigger.TriggerTypeEnum;
import com.xxl.job.core.openapi.admin.dto.CallbackData;
import com.xxl.job.core.openapi.admin.dto.JobUpdateRequest;
import com.xxl.tool.response.Response;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用真实 MyBatis SQL 和独立 H2 事务验证乐观版本、调度条件回写、完成状态与历史范围保护
 * PostgreSQL interval 只在测试资源中改成 H2 等价表达式，不改生产 SQL
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
class JobSchedulerStateTest {

    /** 测试库的 SQL 查询与断言 */
    private JdbcTemplate jdbc;
    /** 测试 Mapper 共用的会话模板 */
    private SqlSessionTemplate sessions;
    /** 状态写入共用的事务管理器 */
    private DataSourceTransactionManager transactions;
    /** 任务持久化仓储 */
    private JobTaskRepositoryImpl tasks;

    @BeforeEach
    void setUp() throws Exception {
        var dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:job-state-%s;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000"
                .formatted(UUID.randomUUID()), "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        transactions = new DataSourceTransactionManager(dataSource);
        String migration;
        try (var input = getClass().getResourceAsStream("/db/migration/V1.0.0_1__init_job_schema.sql")) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (String table : List.of("xxl_job_lock", "xxl_job_group", "xxl_job_info", "xxl_job_logglue",
            "xxl_job_log", "xxl_job_registry", "xxl_job_log_report")) {
            int start = migration.indexOf("CREATE TABLE public.%s\n(".formatted(table));
            jdbc.execute(migration.substring(start, migration.indexOf(");", start) + 2));
        }
        jdbc.update("INSERT INTO public.xxl_job_lock VALUES ('schedule_lock')");
        jdbc.update("INSERT INTO public.xxl_job_group(id,app_name,name,address_type) VALUES(3,'original','原分组',0)");
        jdbc.update("INSERT INTO public.xxl_job_info(id,job_group,name,author,schedule_type,schedule_conf,"
            + "executor_handler,glue_type,glue_source,trigger_status,trigger_next_time,misfire_strategy) "
            + "VALUES(7,3,'original','operator','FIX_RATE','60','handler','GLUE_SHELL','old-source',1,123456,'FIRE_ONCE_NOW')");
        jdbc.update("INSERT INTO public.xxl_job_log(id,job_group,job_id,trigger_code,handle_code) "
            + "VALUES(11,3,7,200,0)");

        Configuration configuration = new Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        var dates = new ShanghaiDateTypeHandler();
        configuration.getTypeHandlerRegistry().register(Date.class, JdbcType.TIMESTAMP, dates);
        configuration.getTypeHandlerRegistry().register(Date.class, dates);
        Resource[] resources;
        try (var resourceContext = new GenericApplicationContext()) {
            resources = resourceContext.getResources("classpath*:job-mapper/**/*.xml");
        }
        for (int index = 0; index < resources.length; index++) {
            if ("JobRegistryMapper.xml".equals(resources[index].getFilename())) {
                String registry;
                try (var input = resources[index].getInputStream()) {
                    registry = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                }
                resources[index] = new ByteArrayResource(registry.replace(
                    "(#{timeout} * INTERVAL '1 second')",
                    "(CAST(#{timeout} AS INTEGER) * INTERVAL '1' SECOND)").getBytes(StandardCharsets.UTF_8),
                    "H2-compatible JobRegistryMapper.xml");
            }
        }
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setTransactionFactory(new SpringManagedTransactionFactory());
        factory.setConfiguration(configuration);
        factory.setMapperLocations(resources);
        sessions = new SqlSessionTemplate(factory.getObject());
        tasks = new JobTaskRepositoryImpl(
            sessions.getMapper(JobTaskMapper.class), new JobPersistenceAssemblerImpl(), new JobReadAssemblerImpl());
    }

    @AfterEach
    void tearDown() {
        JobDataScopeHolder.clear();
        jdbc.execute("SHUTDOWN");
    }

    @Test
    void versionedCodeConfigurationAndTriggerWritesIsolateColumnsAndRejectStaleVersions() {
        JobTask stale = tasks.findById(7);
        assertThat(stale.getVersion()).isZero();
        assertThat(stale.getScheduleVersion()).isZero();
        jdbc.update("UPDATE public.xxl_job_info SET trigger_status=0,trigger_next_time=0,"
            + "job_group=4,glue_source='new-source',version=1,schedule_version=1 WHERE id=7");
        stale.setGlueSource("must-not-write");
        stale.setGlueRemark("过期保存");
        assertThat(tasks.updateCode(stale)).isZero();
        assertThat(tasks.updateConfiguration(stale, false)).isZero();
        assertThat(tasks.updateTriggerState(stale, 1)).isZero();

        JobTask fresh = tasks.findById(7);
        fresh.setGlueSource("saved-source");
        fresh.setGlueRemark("版本保存");
        assertThat(tasks.updateCode(fresh)).isEqualTo(1);
        JobTask afterCode = tasks.findById(7);
        assertThat(afterCode.getVersion()).isEqualTo(2);
        assertThat(afterCode.getScheduleVersion()).isEqualTo(1L);
        assertThat(afterCode.getTriggerStatus()).isZero();
        assertThat(afterCode.getTriggerNextTime()).isZero();
        assertThat(afterCode.getJobGroup()).isEqualTo(4);

        afterCode.setGlueSource("must-not-overwrite");
        assertThat(tasks.updateConfiguration(afterCode, false)).isEqualTo(1);
        JobTask afterConfig = tasks.findById(7);
        assertThat(afterConfig.getVersion()).isEqualTo(3);
        assertThat(afterConfig.getScheduleVersion()).isEqualTo(1L);
        assertThat(afterConfig.getGlueSource()).isEqualTo("saved-source");

        afterConfig.setTriggerNextTime(999_000L);
        assertThat(tasks.updateConfiguration(afterConfig, true)).isEqualTo(1);
        JobTask afterReschedule = tasks.findById(7);
        assertThat(afterReschedule.getVersion()).isEqualTo(4);
        assertThat(afterReschedule.getScheduleVersion()).isEqualTo(2L);
        assertThat(afterReschedule.getTriggerNextTime()).isEqualTo(999_000L);

        afterReschedule.setTriggerStatus(1);
        afterReschedule.setTriggerNextTime(999_999L);
        afterReschedule.setJobGroup(3);
        assertThat(tasks.updateTriggerState(afterReschedule, 1)).isZero();
        assertThat(tasks.updateTriggerState(afterReschedule, 0)).isEqualTo(1);
        JobTask afterStart = tasks.findById(7);
        assertThat(afterStart.getVersion()).isEqualTo(5);
        assertThat(afterStart.getScheduleVersion()).isEqualTo(3L);
        assertThat(afterStart.getJobGroup()).isEqualTo(4);
        assertThat(afterStart.getGlueSource()).isEqualTo("saved-source");
    }

    @Test
    void twoIndependentTransactionsReadingSameVersionOnlyAllowOneUpdate() throws Exception {
        JobTask firstSnapshot = tasks.findById(7);
        JobTask secondSnapshot = tasks.findById(7);
        CountDownLatch bothRead = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> new TransactionTemplate(transactions).execute(status -> {
                bothRead.countDown();
                await(start);
                firstSnapshot.setName("writer-1");
                return tasks.updateConfiguration(firstSnapshot, false);
            }));
            var second = pool.submit(() -> new TransactionTemplate(transactions).execute(status -> {
                bothRead.countDown();
                await(start);
                secondSnapshot.setName("writer-2");
                return tasks.updateConfiguration(secondSnapshot, false);
            }));
            assertThat(bothRead.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS) + second.get(5, TimeUnit.SECONDS)).isEqualTo(1);
        }
        assertThat(tasks.findById(7).getVersion()).isEqualTo(1);
    }

    @Test
    void openApiUpdateAdvancesVersionSoStaleManagementEditConflicts() {
        JobScopeHeader.ScopeRule all = new JobScopeHeader.ScopeRule(JobScopeHeader.ScopeMode.ALL, List.of());
        JobScopeHeader.ResourceScope resource = new JobScopeHeader.ResourceScope(all, all);
        JobDataScopeHolder.set(new JobScopeHeader(resource, resource, resource, true));

        JobResourceAccessGuard access = mock(JobResourceAccessGuard.class);
        when(access.requireWritableTask(7)).thenAnswer(_ -> tasks.findById(7));
        JobTaskService service = new JobTaskService(tasks, access, mock(JobTaskWriteGuard.class),
            new JobTaskCommandAssemblerImpl(), new JobScheduleCalculator(new JobPersistenceAssemblerImpl()),
            mock(JobDispatchPort.class), mock(JobCodeService.class), mock(JobExecutionService.class));
        JobAdminJobBizImpl openApi = new JobAdminJobBizImpl(service, new JobTaskCommandAssemblerImpl());

        JobExecutorDO caller = new JobExecutorDO();
        caller.setId(3);
        JobUpdateRequest request = new JobUpdateRequest();
        request.setId(7);
        request.setName("openapi-updated");
        request.setAuthor("executor");
        request.setScheduleType("FIX_RATE");
        request.setScheduleConf("60");
        request.setMisfireStrategy("DO_NOTHING");
        request.setExecutorRouteStrategy("FIRST");
        request.setExecutorHandler("handler");
        request.setExecutorBlockStrategy("SERIAL_EXECUTION");
        request.setExecutorTimeout(0);
        request.setExecutorFailRetryCount(0);

        Response<String> response = openApi.updateJob(caller, request);
        assertThat(response.isSuccess()).isTrue();
        assertThat(tasks.findById(7).getVersion()).isEqualTo(1);

        JobTaskSaveDTO staleAdmin = new JobTaskSaveDTO(null, 3, "stale-admin", "operator", null,
            "FIX_RATE", "60", "DO_NOTHING", "FIRST", "handler", null, "SERIAL_EXECUTION", 0,
            0, "BEAN", null, null, null, 0);
        assertThatThrownBy(() -> service.update(7, staleAdmin))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getResultCode())
            .isEqualTo(ResultCode.CONCURRENT_UPDATE);
    }

    @Test
    void scheduleConditionalIgnoresManagementVersionButChecksScheduleStateAndMisfire() {
        JobTaskMapper mapper = sessions.getMapper(JobTaskMapper.class);
        jdbc.update("UPDATE public.xxl_job_info SET version=9 WHERE id=7");
        assertThat(mapper.updateScheduleConditional(new JobScheduleUpdateParam(
            7, 123456L, 183456L, 1, 123456L, 0L, "FIX_RATE", "60", "FIRE_ONCE_NOW"))).isEqualTo(1);
        assertThat(tasks.findById(7).getTriggerNextTime()).isEqualTo(183456L);
        assertThat(tasks.findById(7).getVersion()).isEqualTo(9);

        assertThat(mapper.updateScheduleConditional(new JobScheduleUpdateParam(
            7, 183456L, 243456L, 1, 183456L, 0L, "FIX_RATE", "60", "DO_NOTHING"))).isZero();
        assertThat(mapper.updateScheduleConditional(new JobScheduleUpdateParam(
            7, 183456L, 243456L, 1, 183456L, 1L, "FIX_RATE", "60", "FIRE_ONCE_NOW"))).isZero();
        assertThat(mapper.updateScheduleConditional(new JobScheduleUpdateParam(
            7, 183456L, 243456L, 1, 183456L, 0L, "FIX_RATE", "30", null))).isZero();

        JobTaskDO state = mapper.selectScheduleStateById(7);
        assertThat(state.getId()).isEqualTo(7);
        assertThat(state.getTriggerStatus()).isEqualTo(1);
        assertThat(state.getScheduleVersion()).isZero();
        assertThat(state.getMisfireStrategy()).isEqualTo("FIRE_ONCE_NOW");
    }

    @Test
    void callbackConfirmsOnlyCommittedResultsForItsOwnGroup() {
        JobCompleter completer = transactionalCompleter();
        var callback = new CallbackData();
        callback.setLogId(11L);
        callback.setHandleCode(200);
        callback.setHandleMsg("完成");
        assertThat(completer.completeCallback(4, callback)).isFalse();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            assertThat(completer.completeCallback(3, callback)).isTrue();
            status.setRollbackOnly();
        });
        assertThat(jdbc.queryForObject("SELECT handle_code FROM public.xxl_job_log WHERE id=11", Integer.class)).isZero();
        try (var current = mockStatic(JobSchedulerLifecycle.class)) {
            JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
            current.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);
            when(lifecycle.getJobCompleter()).thenReturn(completer);
            JobCompletionManager manager = new JobCompletionManager();
            assertThat(manager.callback(3, List.of(callback)).isSuccess()).isTrue();
            assertThat(jdbc.queryForObject("SELECT handle_code FROM public.xxl_job_log WHERE id=11", Integer.class)).isEqualTo(200);
            var unmatched = manager.callback(4, List.of(callback));
            assertThat(unmatched.getCode()).isEqualTo(410);
            assertThat(unmatched.getData()).isEqualTo("[11]");
        }
        callback.setHandleCode(500);
        assertThat(completer.completeCallback(3, callback)).isTrue();
        assertThat(completer.completeCallback(4, callback)).isFalse();
        assertThat(jdbc.queryForObject("SELECT handle_code FROM public.xxl_job_log WHERE id=11", Integer.class)).isEqualTo(200);
    }

    @Test
    void twoIndependentCompletionTransactionsOnlyFinishOnce() throws Exception {
        JobCompleter completer = transactionalCompleter();
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> { await(start); return completer.complete(completion(200)); });
            var second = pool.submit(() -> { await(start); return completer.complete(completion(500)); });
            start.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS) + second.get(5, TimeUnit.SECONDS)).isEqualTo(1);
            int settled = jdbc.queryForObject("SELECT handle_code FROM public.xxl_job_log WHERE id=11", Integer.class);
            assertThat(settled).isIn(200, 500);
            assertThat(completer.complete(completion(500))).isZero();
            assertThat(jdbc.queryForObject("SELECT handle_code FROM public.xxl_job_log WHERE id=11", Integer.class))
                .isEqualTo(settled);
        }
    }

    @Test
    void rollingBackCompletionDoesNotDispatchChildren() {
        jdbc.update("UPDATE public.xxl_job_info SET child_jobid='8' WHERE id=7");
        JobCompleter completer = transactionalCompleter();
        try (var lifecycle = mockStatic(JobSchedulerLifecycle.class)) {
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                assertThat(completer.complete(completion(200))).isEqualTo(1);
                lifecycle.verify(JobSchedulerLifecycle::getInstance, never());
                status.setRollbackOnly();
            });
            lifecycle.verify(JobSchedulerLifecycle::getInstance, never());
        }
        assertThat(jdbc.queryForObject("SELECT handle_code FROM public.xxl_job_log WHERE id=11", Integer.class))
            .isZero();
    }

    @Test
    void successfulCompletionDispatchesChildrenAfterCommitOnlyOnce() {
        jdbc.update("UPDATE public.xxl_job_info SET child_jobid='8' WHERE id=7");
        JobCompleter completer = transactionalCompleter();
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        JobTriggerPoolManager triggerPool = mock(JobTriggerPoolManager.class);
        when(lifecycle.getJobTriggerPoolManager()).thenReturn(triggerPool);
        when(triggerPool.trigger(8, TriggerTypeEnum.PARENT, -1, null, null, null)).thenReturn(true);
        try (var current = mockStatic(JobSchedulerLifecycle.class)) {
            current.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                assertThat(completer.complete(completion(200))).isEqualTo(1);
                verify(triggerPool, never()).trigger(8, TriggerTypeEnum.PARENT, -1, null, null, null);
            });
            verify(triggerPool, times(1)).trigger(8, TriggerTypeEnum.PARENT, -1, null, null, null);
            assertThat(completer.complete(completion(200))).isZero();
            verify(triggerPool, times(1)).trigger(8, TriggerTypeEnum.PARENT, -1, null, null, null);
        }
        assertThat(jdbc.queryForObject("SELECT handle_msg FROM public.xxl_job_log WHERE id=11", String.class))
            .doesNotContain("未进入触发队列");
    }

    @Test
    void rejectedChildTriggerIsRecordedInTheParentMessage() {
        jdbc.update("UPDATE public.xxl_job_info SET child_jobid='8,9' WHERE id=7");
        JobCompleter completer = transactionalCompleter();
        JobSchedulerLifecycle lifecycle = mock(JobSchedulerLifecycle.class);
        JobTriggerPoolManager triggerPool = mock(JobTriggerPoolManager.class);
        when(lifecycle.getJobTriggerPoolManager()).thenReturn(triggerPool);
        when(triggerPool.trigger(8, TriggerTypeEnum.PARENT, -1, null, null, null)).thenReturn(true);
        when(triggerPool.trigger(9, TriggerTypeEnum.PARENT, -1, null, null, null)).thenReturn(false);
        try (var current = mockStatic(JobSchedulerLifecycle.class)) {
            current.when(JobSchedulerLifecycle::getInstance).thenReturn(lifecycle);
            new TransactionTemplate(transactions).executeWithoutResult(status ->
                assertThat(completer.complete(completion(200))).isEqualTo(1));
        }
        String message = jdbc.queryForObject("SELECT handle_msg FROM public.xxl_job_log WHERE id=11", String.class);
        assertThat(message).contains("[任务ID=9], 触发失败, 触发备注: 未进入触发队列").doesNotContain("[任务ID=8], 触发失败");
        assertThat(jdbc.queryForObject("SELECT handle_code FROM public.xxl_job_log WHERE id=11", Integer.class))
            .isEqualTo(200);
    }

    @Test
    void conditionalHandleUpdateCannotOverwriteACompletedResult() {
        jdbc.update("UPDATE public.xxl_job_log SET handle_code=200,handle_msg='actual-success' WHERE id=11");
        assertThat(sessions.getMapper(JobExecutionMapper.class).updateHandleInfo(completion(500))).isZero();
        assertThat(jdbc.queryForObject("SELECT handle_msg FROM public.xxl_job_log WHERE id=11", String.class))
            .isEqualTo("actual-success");
    }

    @Test
    void staleAutomaticRefreshCannotRestoreManualModeAndDoesNotIncrementVersion() {
        JobExecutorMapper groups = sessions.getMapper(JobExecutorMapper.class);
        JobExecutorDO stale = groups.selectById(3);
        stale.setAddressList("http://old-node");
        jdbc.update("UPDATE public.xxl_job_group SET address_type=1,address_list='http://manual',name='新标题' WHERE id=3");
        assertThat(groups.updateAutomaticAddress(stale.getId(), stale.getAppName(), stale.getAddressList(), new Date())).isZero();
        assertThat(groups.selectById(3).getAddressList()).isEqualTo("http://manual");
        assertThat(groups.selectById(3).getName()).isEqualTo("新标题");

        jdbc.update("UPDATE public.xxl_job_group SET address_type=0,app_name='changed' WHERE id=3");
        assertThat(groups.updateAutomaticAddress(stale.getId(), stale.getAppName(), stale.getAddressList(), new Date())).isZero();
        assertThat(groups.selectById(3).getAppName()).isEqualTo("changed");
        stale.setAppName("changed");
        assertThat(groups.updateAutomaticAddress(stale.getId(), stale.getAppName(), stale.getAddressList(), new Date())).isEqualTo(1);
        assertThat(groups.selectById(3).getName()).isEqualTo("新标题");
        assertThat(groups.selectById(3).getVersion()).isZero();
        assertThat(groups.updateAutomaticAddress(3, "changed", stale.getAddressList(), new Date())).isZero();
        assertThat(groups.updateAutomaticAddress(3, "changed", null, new Date())).isEqualTo(1);
        assertThat(groups.updateAutomaticAddress(3, "changed", null, new Date())).isZero();
        assertThat(groups.deleteById(3, 1)).isZero();
        assertThat(groups.deleteById(3, 0)).isEqualTo(1);
    }

    @Test
    void expiredRegistryIdsAboveTheIntegerRangeAreReadAndDeleted() {
        jdbc.update("INSERT INTO public.xxl_job_registry(id,registry_group,registry_key,registry_value,update_time) "
            + "VALUES(2147483647,'EXECUTOR','probe','http://low',TIMESTAMP '2026-09-29 00:00:00'),"
            + "(2147483648,'EXECUTOR','probe','http://high',TIMESTAMP '2026-09-29 00:00:00')");
        JobRegistryMapper registry = sessions.getMapper(JobRegistryMapper.class);
        List<Long> ids = registry.selectDead(90, Date.from(Instant.parse("2026-09-30T00:00:00Z")));
        assertThat(ids).containsExactlyInAnyOrder(2147483647L, 2147483648L);
        assertThat(registry.deleteDead(ids)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM public.xxl_job_registry", Integer.class)).isZero();
    }

    @Test
    void historicalGroupQueriesRespectTrustedScopeIncludingDeletedGroups() {
        jdbc.update("INSERT INTO public.xxl_job_log(id,job_group,job_id,trigger_code,handle_code) "
            + "VALUES(12,99,7,200,200),(13,77,7,200,200)");
        JobExecutionMapper executions = sessions.getMapper(JobExecutionMapper.class);
        assertThat(executions.selectHistoricalGroupIds(List.of(3, 99))).containsExactly(3, 99);
        assertThat(executions.selectHistoricalGroupIds(List.of())).isEmpty();
        assertThat(executions.selectHistoricalGroupIds(null)).containsExactly(3, 77, 99);
        JobExecutorMapper groups = sessions.getMapper(JobExecutorMapper.class);
        assertThat(groups.selectByIds(List.of(3, 99))).extracting(JobExecutorDO::getId).containsExactly(3);
        assertThat(groups.selectByIds(List.of())).isEmpty();
    }

    private JobCompleter transactionalCompleter() {
        var target = new JobCompleter(sessions.getMapper(JobExecutionMapper.class),
            sessions.getMapper(JobTaskMapper.class));
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("transactionManager", transactions);
        var interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(transactions);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        interceptor.setBeanFactory(beans);
        var proxy = new ProxyFactory(target);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice(interceptor);
        return (JobCompleter) proxy.getProxy();
    }

    private static JobExecutionDO completion(int code) {
        JobExecutionDO result = new JobExecutionDO();
        result.setId(11L);
        result.setJobId(7);
        result.setHandleCode(code);
        result.setHandleTime(new Date());
        result.setHandleMsg("result-%d".formatted(code));
        return result;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("测试时序未完成");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError(ex);
        }
    }
}
