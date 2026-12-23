/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.datascope;

import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.inner.BaseMultiTableInnerInterceptor;
import cn.zclabs.panova.jobserver.common.enums.ResultCode;
import cn.zclabs.panova.jobserver.common.exception.BizException;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobDataScopeHolder.ScopeState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.update.Update;
import org.apache.commons.lang3.StringUtils;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.reflection.property.PropertyTokenizer;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 调度端 MyBatis-Plus 数据范围拦截器
 * <p>
 * 仅对已登记的三张调度核心表在启用管理端数据范围上下文时注入白名单 WHERE 条件，
 * 读取默认按 READ，WRITE 上下文与 UPDATE/DELETE 目标表按 WRITE；所有参数通过 JDBC 占位符安全绑定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Slf4j
@RequiredArgsConstructor
public class JobDataScopeInnerInterceptor extends BaseMultiTableInnerInterceptor {

    /**
     * 标记 BoundSql 已完成改写的内部键
     */
    private static final String REWRITTEN_FLAG = "_JOB_DATA_SCOPE_REWRITTEN";

    /**
     * 识别改写完成的唯一身份对象
     */
    private static final Object REWRITTEN_MARKER = new Object();

    /**
     * 附加参数名固定前缀
     */
    private static final String PARAM_NAME_PREFIX = "__jobScope_";

    /**
     * 查询标签：READ 规则
     */
    private static final String ACTION_READ = "READ";

    /**
     * 写入标签：WRITE 规则
     */
    private static final String ACTION_WRITE = "WRITE";

    /**
     * 简单标识符匹配模式，用于快速判断 SQL 是否提及受控表名
     */
    private static final Pattern IDENTIFIER_TOKEN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    /**
     * 编译器实例
     */
    private final JobScopeFilterCompiler compiler;

    @Override
    @SuppressWarnings({"rawtypes", "RedundantSuppression"})
    public void beforeQuery(Executor executor, MappedStatement mappedStatement, Object parameter, RowBounds rowBounds,
                            ResultHandler resultHandler, BoundSql boundSql) {
        rewrite(mappedStatement, boundSql);
    }

    @Override
    public void beforePrepare(StatementHandler statementHandler, Connection connection, Integer transactionTimeout) {
        PluginUtils.MPStatementHandler handler = PluginUtils.mpStatementHandler(statementHandler);
        MappedStatement mappedStatement = handler.mappedStatement();
        SqlCommandType commandType = mappedStatement.getSqlCommandType();
        if (commandType != SqlCommandType.UPDATE && commandType != SqlCommandType.DELETE && commandType != SqlCommandType.INSERT) {
            return;
        }
        rewrite(mappedStatement, handler.boundSql());
    }

    @Override
    protected void processSelect(Select select, int index, String sql, Object parserContext) {
        processSelectBody(select, ACTION_READ);
        if (select.getWithItemsList() != null) {
            select.getWithItemsList().forEach(item -> processSelectBody(item.getSelect(), ACTION_READ));
        }
    }

    @Override
    protected void processUpdate(Update update, int index, String sql, Object parserContext) {
        if (update.getUpdateSets() != null) {
            update.getUpdateSets().stream()
                .flatMap(set -> set.getValues().stream())
                .filter(Select.class::isInstance)
                .map(Select.class::cast)
                .forEach(select -> processSelectBody(select, ACTION_READ));
        }
        update.setWhere(andExpression(update.getTable(), update.getWhere(), ACTION_WRITE));
    }

    @Override
    protected void processDelete(Delete delete, int index, String sql, Object parserContext) {
        delete.setWhere(andExpression(delete.getTable(), delete.getWhere(), ACTION_WRITE));
    }

    @Override
    protected void processInsert(Insert insert, int index, String sql, Object parserContext) {
        if (insert.getSelect() != null) {
            processSelectBody(insert.getSelect(), ACTION_READ);
        }
    }

    @Override
    public Expression buildTableExpression(Table table, Expression where, String whereSegment) {
        String normalizedTable = normalizeTableName(table.getName());
        if (!compiler.isManagedTable(normalizedTable)) {
            return null;
        }
        ScopeState state = JobDataScopeHolder.current();
        if (state == null || state.unscoped()) {
            return null;
        }
        boolean writeAction = ACTION_WRITE.equals(whereSegment) || state.write();
        String qualifier = table.getAlias() == null ? table.getName() : table.getAlias().getName();
        return compiler.compile(normalizedTable, qualifier, writeAction, state.header());
    }

    /**
     * 按当前上下文决定是否改写 SQL 并安全重绑 JDBC 参数
     *
     * @param mappedStatement 当前语句元数据
     * @param boundSql        原 SQL 与参数绑定对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private void rewrite(MappedStatement mappedStatement, BoundSql boundSql) {
        // 1. 跳过已改写语句、未开启数据范围上下文或未涉及受控表的 SQL
        if (boundSql.hasAdditionalParameter(REWRITTEN_FLAG)
            && boundSql.getAdditionalParameter(REWRITTEN_FLAG) == REWRITTEN_MARKER) {
            return;
        }
        if (!JobDataScopeHolder.isScoped()) {
            return;
        }
        String sql = boundSql.getSql();
        if (!mentionsAnyManagedTable(sql)) {
            return;
        }

        // 2. 解析并改写 SQL 条件，解析异常时按失败即拒绝拦截
        compiler.beginStatement();
        String rewritten;
        try {
            rewritten = parserSingle(sql, mappedStatement.getId());
        } catch (RuntimeException ex) {
            compiler.drainParameters();
            log.warn("调度 SQL 解析失败，拒绝放行: statementId={}", mappedStatement.getId(), ex);
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }

        // 3. 将占位标记重绑为 JDBC 参数并标记当前 BoundSql 已完成改写
        bindParameters(mappedStatement, boundSql, rewritten, compiler.drainParameters());
        boundSql.setAdditionalParameter(REWRITTEN_FLAG, REWRITTEN_MARKER);
    }

    /**
     * 将编译器输出的占位标记替换为 JDBC {@code ?} 并按顺序重排 {@link ParameterMapping}
     *
     * @param mappedStatement 语句元数据
     * @param boundSql        原 BoundSql
     * @param rewritten       含占位标记的 SQL
     * @param params          编译器产出的参数列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static void bindParameters(MappedStatement mappedStatement, BoundSql boundSql,
                                       String rewritten, List<Object> params) {
        if (params.isEmpty()) {
            PluginUtils.mpBoundSql(boundSql).sql(rewritten);
            return;
        }

        // 1. 扫描改写后 SQL 中的占位标记并替换为 JDBC 问号占位符
        Map<Integer, Integer> paramByPosition = HashMap.newHashMap(params.size());
        boolean[] seen = new boolean[params.size()];
        StringBuilder sql = new StringBuilder(rewritten.length());
        Matcher matcher = JobScopeFilterCompiler.MARKER_PATTERN.matcher(rewritten);
        int copied = 0;
        while (matcher.find()) {
            int index = Integer.parseInt(matcher.group(1));
            if (index < 0 || index >= params.size() || seen[index]) {
                throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
            }
            seen[index] = true;
            sql.append(rewritten, copied, matcher.start());
            paramByPosition.put(sql.length(), index);
            sql.append('?');
            copied = matcher.end();
        }
        sql.append(rewritten, copied, rewritten.length());
        String finalSql = sql.toString();
        if (paramByPosition.size() != params.size() || finalSql.contains(JobScopeFilterCompiler.MARKER_PREFIX)) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }

        // 2. 按问号出现位置合并原参数映射与新增数据范围参数绑定
        List<Integer> placeholders = jdbcPlaceholderPositions(finalSql);
        List<ParameterMapping> original = boundSql.getParameterMappings();
        if (placeholders.size() != original.size() + params.size()) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }
        Set<String> reserved = collectReservedParamNames(boundSql, original);
        List<ParameterMapping> mappings = new ArrayList<>(placeholders.size());
        int originalIndex = 0;
        int suffix = 0;
        for (Integer pos : placeholders) {
            Integer paramIndex = paramByPosition.get(pos);
            if (paramIndex == null) {
                if (originalIndex >= original.size()) {
                    throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
                }
                mappings.add(original.get(originalIndex++));
                continue;
            }
            String name;
            do {
                name = PARAM_NAME_PREFIX + suffix++;
            } while (reserved.contains(name) || boundSql.hasAdditionalParameter(name));
            reserved.add(name);
            Object value = params.get(paramIndex);
            mappings.add(new ParameterMapping.Builder(mappedStatement.getConfiguration(), name, value.getClass()).build());
            boundSql.setAdditionalParameter(name, value);
        }
        PluginUtils.mpBoundSql(boundSql).sql(finalSql);
        PluginUtils.mpBoundSql(boundSql).parameterMappings(mappings);
    }

    /**
     * 快速扫描 SQL 中出现的表名标识符
     *
     * @param sql 原始 SQL
     * @return {@code boolean} 提及任一白名单表时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private boolean mentionsAnyManagedTable(String sql) {
        if (StringUtils.isBlank(sql)) {
            return false;
        }
        Set<String> managed = compiler.managedTables();
        Matcher matcher = IDENTIFIER_TOKEN.matcher(sql);
        while (matcher.find()) {
            if (managed.contains(matcher.group().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 规范化物理表名，去掉 schema 前缀与引号并转为小写
     *
     * @param tableName 原始表名
     * @return {@link String} 规范化表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static String normalizeTableName(String tableName) {
        if (StringUtils.isBlank(tableName)) {
            return "";
        }
        String trimmed = tableName.trim();
        int dot = trimmed.lastIndexOf('.');
        String base = dot >= 0 ? trimmed.substring(dot + 1) : trimmed;
        return base.replace("\"", "").replace("`", "").toLowerCase(Locale.ROOT);
    }

    /**
     * 收集原始 SQL 已使用的参数名，避免附加参数命名冲突
     *
     * @param boundSql 当前 SQL 绑定信息
     * @param original 原参数映射集合
     * @return {@link Set} 已占用参数名集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static Set<String> collectReservedParamNames(BoundSql boundSql, List<ParameterMapping> original) {
        Set<String> names = new HashSet<>();
        for (ParameterMapping mapping : original) {
            if (mapping != null && StringUtils.isNotBlank(mapping.getProperty())) {
                names.add(mapping.getProperty());
                String root = new PropertyTokenizer(mapping.getProperty()).getName();
                if (StringUtils.isNotBlank(root)) {
                    names.add(root);
                }
            }
        }
        return names;
    }

    /**
     * 扫描可执行 SQL 中的 JDBC {@code ?} 占位符下标，跳过字符串字面量、注释及双引号标识符
     *
     * @param sql 目标 SQL
     * @return {@link List} 占位符下标升序列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static List<Integer> jdbcPlaceholderPositions(String sql) {
        List<Integer> positions = new ArrayList<>();
        int len = sql.length();
        int index = 0;
        while (index < len) {
            char ch = sql.charAt(index);
            if (ch == '\'' || ch == '"') {
                index = skipQuoted(sql, index, ch);
                continue;
            }
            if (ch == '-' && index + 1 < len && sql.charAt(index + 1) == '-') {
                index = skipLineComment(sql, index + 2);
                continue;
            }
            if (ch == '/' && index + 1 < len && sql.charAt(index + 1) == '*') {
                index = skipBlockComment(sql, index + 2);
                continue;
            }
            if (ch == '?') {
                positions.add(index);
            }
            index++;
        }
        return positions;
    }

    /**
     * 跳过单引号或双引号字符串字面量，防止内部问号被误判为占位符
     *
     * @param sql   SQL 文本
     * @param start 引号起始下标
     * @param quote 引号字符
     * @return {@code int} 闭合引号后的下标
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static int skipQuoted(String sql, int start, char quote) {
        int len = sql.length();
        int index = start + 1;
        while (index < len) {
            if (sql.charAt(index) == quote) {
                if (index + 1 < len && sql.charAt(index + 1) == quote) {
                    index += 2;
                    continue;
                }
                return index + 1;
            }
            index++;
        }
        return len;
    }

    /**
     * 跳过单行 SQL 注释
     *
     * @param sql   SQL 文本
     * @param start 注释起始下标
     * @return {@code int} 行末下标
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static int skipLineComment(String sql, int start) {
        int len = sql.length();
        int index = start;
        while (index < len && sql.charAt(index) != '\n') {
            index++;
        }
        return index;
    }

    /**
     * 跳过块级 SQL 注释
     *
     * @param sql   SQL 文本
     * @param start 注释起始下标
     * @return {@code int} 注释闭合后的下标
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static int skipBlockComment(String sql, int start) {
        int close = sql.indexOf("*/", start);
        return close < 0 ? sql.length() : close + 2;
    }
}
