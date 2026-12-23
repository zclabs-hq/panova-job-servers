/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.datascope;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader.FilterNode;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader.ResourceScope;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader.ScopeMode;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader.ScopeRule;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutionDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobExecutorDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject.JobTaskDO;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutionMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobExecutorMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.mapper.JobTaskMapper;
import cn.zclabs.panova.jobserver.infrastructure.persistence.typehandler.ShanghaiDateTypeHandler;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 基于真实 MyBatis-Plus SQL 链路和 H2 PostgreSQL 模式验证调度端数据范围拦截与白名单编译
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
class JobDataScopeInnerInterceptorTest {

    /**
     * 测试库 JDBC 操作
     */
    private JdbcTemplate jdbc;

    /**
     * 执行器分组 Mapper
     */
    private JobExecutorMapper executorMapper;

    /**
     * 调度任务 Mapper
     */
    private JobTaskMapper taskMapper;

    /**
     * 执行记录 Mapper
     */
    private JobExecutionMapper executionMapper;

    @BeforeEach
    void setUp() throws Exception {
        var dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:job-scope-%s;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"
                .formatted(UUID.randomUUID()), "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        String migration;
        try (var input = getClass().getResourceAsStream("/db/migration/V1.0.0_1__init_job_schema.sql")) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (String table : List.of("xxl_job_group", "xxl_job_info", "xxl_job_log")) {
            int start = migration.indexOf("CREATE TABLE public.%s\n(".formatted(table));
            jdbc.execute(migration.substring(start, migration.indexOf(");", start) + 2));
        }
        jdbc.update("INSERT INTO public.xxl_job_group(id,app_name,name,address_type) VALUES(10,'alpha-exec','Alpha',0)");
        jdbc.update("INSERT INTO public.xxl_job_group(id,app_name,name,address_type) VALUES(20,'beta-exec','Beta',0)");
        jdbc.update("INSERT INTO public.xxl_job_info(id,job_group,name,author,schedule_type,schedule_conf,"
            + "executor_handler,glue_type,trigger_status) VALUES(101,10,'alpha-task','ops','CRON','0 * * * * ?','h1','BEAN',0)");
        jdbc.update("INSERT INTO public.xxl_job_info(id,job_group,name,author,schedule_type,schedule_conf,"
            + "executor_handler,glue_type,trigger_status) VALUES(201,20,'beta-task','ops','CRON','0 * * * * ?','h2','BEAN',0)");
        jdbc.update("INSERT INTO public.xxl_job_log(id,job_group,job_id,trigger_code,handle_code) VALUES(1001,10,101,200,0)");
        jdbc.update("INSERT INTO public.xxl_job_log(id,job_group,job_id,trigger_code,handle_code) VALUES(2001,20,201,200,0)");

        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new JobDataScopeInnerInterceptor(new JobScopeFilterCompiler()));
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.POSTGRE_SQL));

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.addInterceptor(interceptor);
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
        SqlSessionFactory sqlSessionFactory = factory.getObject();
        SqlSessionTemplate template = new SqlSessionTemplate(sqlSessionFactory);
        executorMapper = template.getMapper(JobExecutorMapper.class);
        taskMapper = template.getMapper(JobTaskMapper.class);
        executionMapper = template.getMapper(JobExecutionMapper.class);
    }

    @AfterEach
    void tearDown() {
        JobDataScopeHolder.clear();
        jdbc.execute("SHUTDOWN");
    }

    @Test
    void enforcesAllNoneCustomReadWriteAndWhitelistFilters() {
        ScopeRule all = new ScopeRule(ScopeMode.ALL, List.of());
        ScopeRule none = new ScopeRule(ScopeMode.NONE, List.of());

        // 1. ALL 范围放行全部执行器、任务与执行记录
        JobDataScopeHolder.set(new JobScopeHeader(
            new ResourceScope(all, all), new ResourceScope(all, all), new ResourceScope(all, all), false));
        assertThat(executorMapper.selectByIds(null)).extracting(JobExecutorDO::getId).containsExactly(10, 20);
        assertThat(taskMapper.selectAllCount()).isEqualTo(2);

        // 2. NONE 范围对三个资源均过滤为空
        JobDataScopeHolder.set(new JobScopeHeader(
            new ResourceScope(none, none), new ResourceScope(none, none), new ResourceScope(none, none), false));
        assertThat(executorMapper.selectByIds(null)).isEmpty();
        assertThat(taskMapper.selectById(101)).isNull();
        assertThat(executionMapper.selectById(1001L)).isNull();

        // 3. CUSTOM 白名单规则分别作用于 executor.appName、task.jobGroup 与 execution.jobGroup
        FilterNode alphaGroupRead = groupRule("appName", "CONTAINS", "alpha");
        FilterNode group10Read = groupRule("jobGroup", "EQ", 10);
        FilterNode group20Write = groupRule("jobGroup", "IN", List.of(20));
        JobDataScopeHolder.set(new JobScopeHeader(
            new ResourceScope(new ScopeRule(ScopeMode.CUSTOM, List.of(alphaGroupRead)), none),
            new ResourceScope(new ScopeRule(ScopeMode.CUSTOM, List.of(group10Read)),
                new ScopeRule(ScopeMode.CUSTOM, List.of(group20Write))),
            new ResourceScope(new ScopeRule(ScopeMode.CUSTOM, List.of(group10Read)), all),
            false));

        assertThat(executorMapper.selectByIds(null)).extracting(JobExecutorDO::getAppName).containsExactly("alpha-exec");
        assertThat(taskMapper.selectById(101)).extracting(JobTaskDO::getId).isEqualTo(101);
        assertThat(taskMapper.selectById(201)).isNull();
        assertThat(executionMapper.selectById(1001L)).extracting(JobExecutionDO::getId).isEqualTo(1001L);
        assertThat(executionMapper.selectById(2001L)).isNull();

        // WRITE 规则只允许操作 20 分组，READ 规则上的 101 在 WRITE 上下文及 DELETE 中均被拦截
        JobDataScopeHolder.callWithWriteRules(() -> {
            assertThat(taskMapper.selectById(101)).isNull();
            assertThat(taskMapper.selectById(201)).extracting(JobTaskDO::getId).isEqualTo(201);
            return null;
        });
        assertThat(taskMapper.deleteById(101, 0)).isZero();

        // 4. 非白名单列或未授权操作符按失败即拒绝回退为无行
        FilterNode illegalField = groupRule("author", "EQ", "ops");
        JobDataScopeHolder.set(new JobScopeHeader(
            new ResourceScope(all, all),
            new ResourceScope(new ScopeRule(ScopeMode.CUSTOM, List.of(illegalField)), none),
            new ResourceScope(all, all),
            false));
        assertThat(taskMapper.selectById(101)).isNull();

        // 5. callUnscoped 跳过过滤
        JobDataScopeHolder.runUnscoped(() -> assertThat(taskMapper.selectById(101)).isNotNull());
    }

    @Test
    void enforcesAlignedTenLayerDepthAndRejectsIncompleteOrOverLimitBranches() {
        ScopeRule all = new ScopeRule(ScopeMode.ALL, List.of());
        ScopeRule none = new ScopeRule(ScopeMode.NONE, List.of());

        // 1. 10 层嵌套分组下的叶子规则必须完整保留并命中 10 分组（跳过 20 分组）
        FilterNode depth10AndRule = new FilterNode("GROUP", "AND", List.of(
            ruleNode("jobGroup", "GTE", 10),
            nestedGroupNode(9, "AND", ruleNode("jobGroup", "EQ", 10))),
            null, null, null);
        JobDataScopeHolder.set(new JobScopeHeader(
            new ResourceScope(all, all),
            new ResourceScope(new ScopeRule(ScopeMode.CUSTOM, List.of(depth10AndRule)), none),
            new ResourceScope(all, all),
            false));
        assertThat(taskMapper.selectById(101)).extracting(JobTaskDO::getId).isEqualTo(101);
        assertThat(taskMapper.selectById(201)).isNull();

        // 2. 11 层嵌套分组超限时整条分支含 AND 与 OR 内同级规则一并回退为 1 = 0
        FilterNode depth11OrRule = new FilterNode("GROUP", "OR", List.of(
            ruleNode("jobGroup", "EQ", 10),
            nestedGroupNode(10, "AND", ruleNode("jobGroup", "EQ", 20))),
            null, null, null);
        JobDataScopeHolder.set(new JobScopeHeader(
            new ResourceScope(all, all),
            new ResourceScope(new ScopeRule(ScopeMode.CUSTOM, List.of(depth11OrRule)), none),
            new ResourceScope(all, all),
            false));
        assertThat(taskMapper.selectAllCount()).isZero();

        // 3. 200 条规则与 500 个 IN 枚举值放行，201 条规则或 501 个 IN 枚举值整支拒绝
        List<FilterNode> rules200 = java.util.stream.IntStream.rangeClosed(1, 200)
            .mapToObj(i -> ruleNode("jobGroup", "EQ", i == 1 ? 10 : 999))
            .toList();
        FilterNode group200 = new FilterNode("GROUP", "OR", rules200, null, null, null);
        FilterNode group500In = groupRule("jobGroup", "IN",
            java.util.stream.IntStream.rangeClosed(1, 500).map(i -> i == 1 ? 10 : 1000 + i).boxed().toList());
        JobDataScopeHolder.set(new JobScopeHeader(
            new ResourceScope(all, all),
            new ResourceScope(new ScopeRule(ScopeMode.CUSTOM, List.of(group200)),
                new ScopeRule(ScopeMode.CUSTOM, List.of(group500In))),
            new ResourceScope(all, all),
            false));
        assertThat(taskMapper.selectById(101)).isNotNull();
        assertThat(taskMapper.selectById(201)).isNull();

        List<FilterNode> rules201 = new java.util.ArrayList<>(rules200);
        rules201.add(ruleNode("jobGroup", "EQ", 20));
        FilterNode group201 = new FilterNode("GROUP", "OR", rules201, null, null, null);
        FilterNode group501In = groupRule("jobGroup", "IN",
            java.util.stream.IntStream.rangeClosed(1, 501).map(i -> i == 1 ? 10 : 1000 + i).boxed().toList());
        JobDataScopeHolder.set(new JobScopeHeader(
            new ResourceScope(all, all),
            new ResourceScope(new ScopeRule(ScopeMode.CUSTOM, List.of(group201)),
                new ScopeRule(ScopeMode.CUSTOM, List.of(group501In))),
            new ResourceScope(all, all),
            false));
        assertThat(taskMapper.selectAllCount()).isZero();
        JobDataScopeHolder.callWithWriteRules(() -> {
            assertThat(taskMapper.selectById(101)).isNull();
            return null;
        });

        // 4. 多角色 OR 合并时非法角色分支不影响另一个合法角色分支
        FilterNode validBranch = groupRule("jobGroup", "EQ", 20);
        JobDataScopeHolder.set(new JobScopeHeader(
            new ResourceScope(all, all),
            new ResourceScope(new ScopeRule(ScopeMode.CUSTOM, List.of(depth11OrRule, validBranch)), none),
            new ResourceScope(all, all),
            false));
        assertThat(taskMapper.selectById(101)).isNull();
        assertThat(taskMapper.selectById(201)).extracting(JobTaskDO::getId).isEqualTo(201);
    }

    private static FilterNode ruleNode(String fieldKey, String operator, Object value) {
        return new FilterNode("RULE", null, List.of(), fieldKey, operator, value);
    }

    private static FilterNode nestedGroupNode(int extraLevels, String logic, FilterNode leaf) {
        FilterNode current = leaf;
        for (int i = 0; i < extraLevels; i++) {
            current = new FilterNode("GROUP", logic, List.of(current), null, null, null);
        }
        return current;
    }

    /**
     * 构造仅包含单条叶子规则的根节点，与前端/桥接传参结构一致
     *
     * @param fieldKey 白名单字段标识
     * @param operator 筛选操作符
     * @param value    比较值
     * @return {@link FilterNode} 筛选树根节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    private static FilterNode groupRule(String fieldKey, String operator, Object value) {
        return new FilterNode("GROUP", "AND",
            List.of(new FilterNode("RULE", null, List.of(), fieldKey, operator, value)),
            null, null, null);
    }
}
