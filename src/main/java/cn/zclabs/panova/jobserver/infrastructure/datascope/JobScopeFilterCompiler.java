/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.datascope;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader.FilterNode;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader.ResourceScope;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader.ScopeMode;
import cn.zclabs.panova.jobserver.infrastructure.datascope.JobScopeHeader.ScopeRule;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 调度端白名单数据范围编译器
 * <p>
 * 只接受 {@code xxl_job_group}（id、appName）、{@code xxl_job_info}（jobGroup）、
 * {@code xxl_job_log}（jobGroup）四列及明确允许的筛选操作符，使用占位标记输出参数化表达式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public class JobScopeFilterCompiler {

    /**
     * 占位标记前缀
     */
    public static final String MARKER_PREFIX = "__job_ds_";

    /**
     * 占位标记后缀
     */
    public static final String MARKER_SUFFIX = "__";

    /**
     * 占位标记匹配模式
     */
    public static final Pattern MARKER_PATTERN = Pattern.compile(
        Pattern.quote(MARKER_PREFIX) + "(\\d+)" + Pattern.quote(MARKER_SUFFIX));

    /**
     * 安全表别名正则
     */
    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");

    /**
     * 最大分组嵌套层数，与主系统系统设置 maxDepth 上限对齐
     */
    private static final int MAX_DEPTH = 10;

    /**
     * 最大规则条数，与主系统系统设置 maxRules 上限对齐
     */
    private static final int MAX_RULES = 200;

    /**
     * 多选列表上限，与主系统系统设置 maxMultiValues 上限对齐
     */
    private static final int MAX_MULTI_VALUES = 500;

    /**
     * 无行条件常量
     */
    private static final String NO_ROWS_SQL = "1 = 0";

    /**
     * 整数列允许的操作符集合
     */
    private static final Set<String> INTEGER_OPERATORS = Set.of(
        "EQ", "NE", "GT", "GTE", "LT", "LTE", "BETWEEN", "NOT_BETWEEN", "IN", "NOT_IN", "IS_NULL", "IS_NOT_NULL");

    /**
     * 字符串列允许的操作符集合
     */
    private static final Set<String> STRING_OPERATORS = Set.of(
        "EQ", "NE", "CONTAINS", "NOT_CONTAINS", "STARTS_WITH", "ENDS_WITH",
        "IN", "NOT_IN", "IS_EMPTY", "IS_NOT_EMPTY", "IS_NULL", "IS_NOT_NULL");

    /**
     * 白名单表与字段定义
     */
    private static final Map<String, Map<String, ColumnSpec>> WHITELIST = Map.of(
        "xxl_job_group", Map.of(
            "id", new ColumnSpec("id", ScalarKind.INTEGER),
            "appName", new ColumnSpec("app_name", ScalarKind.STRING)),
        "xxl_job_info", Map.of(
            "jobGroup", new ColumnSpec("job_group", ScalarKind.INTEGER)),
        "xxl_job_log", Map.of(
            "jobGroup", new ColumnSpec("job_group", ScalarKind.INTEGER))
    );

    /**
     * 当前语句累计的参数列表，按线程隔离
     */
    private final ThreadLocal<List<Object>> pendingParams = ThreadLocal.withInitial(ArrayList::new);

    /**
     * 判断物理表名是否在白名单受控表中
     *
     * @param normalizedTableName 去除 schema 与引号并转小写后的表名
     * @return {@code boolean} 受控表时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public boolean isManagedTable(String normalizedTableName) {
        return normalizedTableName != null && WHITELIST.containsKey(normalizedTableName);
    }

    /**
     * 返回受控表名称集合
     *
     * @return {@link Set} 白名单表名集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public Set<String> managedTables() {
        return WHITELIST.keySet();
    }

    /**
     * 开始编译新 SQL 前重置线程参数列表
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public void beginStatement() {
        pendingParams.get().clear();
    }

    /**
     * 取出当前 SQL 编译出的全部绑定参数并清理线程状态
     *
     * @return {@link List} 按占位序号排列的参数列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public List<Object> drainParameters() {
        List<Object> result = List.copyOf(pendingParams.get());
        pendingParams.remove();
        return result;
    }

    /**
     * 为目标表和读写动作编译 JSqlParser 过滤条件
     *
     * @param normalizedTableName 小写物理表名
     * @param qualifier           SQL 表别名或表名
     * @param writeAction         是否为写动作（WRITE），false 表示 READ
     * @param header              当前请求携带的数据范围头
     * @return {@link Expression} 需要追加到 WHERE 的表达式，全量可见返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public Expression compile(String normalizedTableName, String qualifier,
                              boolean writeAction, JobScopeHeader header) {
        // 1. 校验受控表白名单、表别名安全性与数据范围模式
        Map<String, ColumnSpec> allowedColumns = WHITELIST.get(normalizedTableName);
        if (allowedColumns == null) {
            return null;
        }
        if (header == null || StringUtils.isBlank(qualifier) || !SAFE_IDENTIFIER.matcher(qualifier).matches()) {
            return noRowsExpression();
        }
        ScopeRule rule = selectRule(normalizedTableName, writeAction, header);
        if (rule == null || rule.mode() == null || rule.mode() == ScopeMode.NONE) {
            return noRowsExpression();
        }
        if (rule.mode() == ScopeMode.ALL) {
            return null;
        }
        if (ObjectUtils.isEmpty(rule.filters())) {
            return noRowsExpression();
        }

        // 2. 按角色分支逐条编译过滤条件，多角色之间取逻辑或并解析为 SQL 表达式
        List<Object> params = pendingParams.get();
        List<String> roleBranches = new ArrayList<>();
        for (FilterNode branchRoot : rule.filters()) {
            CompilationSession session = new CompilationSession(qualifier, allowedColumns, params);
            String sql = session.compileBranch(branchRoot);
            if (StringUtils.isNotBlank(sql) && !NO_ROWS_SQL.equals(sql)) {
                roleBranches.add(Chars.LEFT_PAREN + sql + Chars.RIGHT_PAREN);
            }
        }
        if (roleBranches.isEmpty()) {
            return noRowsExpression();
        }
        String combined = roleBranches.size() == 1
            ? roleBranches.getFirst()
            : Chars.LEFT_PAREN + String.join(" OR ", roleBranches) + Chars.RIGHT_PAREN;
        try {
            return CCJSqlParserUtil.parseCondExpression(combined);
        } catch (JSQLParserException ex) {
            return noRowsExpression();
        }
    }

    /**
     * 选择当前表与动作对应的范围规则
     *
     * @param tableName   白名单物理表名
     * @param writeAction 是否为写动作
     * @param header      范围快照
     * @return {@link ScopeRule} 规则对象，缺失时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static ScopeRule selectRule(String tableName, boolean writeAction, JobScopeHeader header) {
        ResourceScope resource = switch (tableName) {
            case "xxl_job_group" -> header.executor();
            case "xxl_job_info" -> header.task();
            case "xxl_job_log" -> header.execution();
            default -> null;
        };
        if (resource == null) {
            return null;
        }
        return writeAction ? resource.write() : resource.read();
    }

    /**
     * 构造恒不成立表达式
     *
     * @return {@link Expression} {@code 1 = 0} 条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static Expression noRowsExpression() {
        try {
            return CCJSqlParserUtil.parseCondExpression(NO_ROWS_SQL);
        } catch (JSQLParserException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * 列标量类型
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private enum ScalarKind {
        /**
         * 32 位整数列
         */
        INTEGER,

        /**
         * 字符串列
         */
        STRING
    }

    /**
     * 白名单列定义
     *
     * @param columnName 物理列名
     * @param kind       标量类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private record ColumnSpec(String columnName, ScalarKind kind) {
    }

    /**
     * 单个角色分支编译会话，遇任何非法节点均整体回退为 {@code 1 = 0}，不影响其他角色分支
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static final class CompilationSession {

        /**
         * 表别名
         */
        private final String qualifier;

        /**
         * 当前表白名单列
         */
        private final Map<String, ColumnSpec> allowedColumns;

        /**
         * 本条 SQL 的全局绑定参数表
         */
        private final List<Object> params;

        /**
         * 本地累积的参数，只有分支整体合法才提交到 params
         */
        private final List<Object> localParams = new ArrayList<>();

        /**
         * 已编译规则数量
         */
        private int ruleCount;

        /**
         * 初始化单分支编译会话
         *
         * @param qualifier      表别名
         * @param allowedColumns 白名单列映射
         * @param params         SQL 全局绑定参数表
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private CompilationSession(String qualifier, Map<String, ColumnSpec> allowedColumns, List<Object> params) {
            this.qualifier = qualifier;
            this.allowedColumns = allowedColumns;
            this.params = params;
        }

        /**
         * 编译单个角色分支根节点，并将本地占位标记重映射为全局序号
         *
         * @param root 分支根节点
         * @return {@link String} SQL 条件文本
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private String compileBranch(FilterNode root) {
            try {
                String compiled = compileNode(root, 1);
                if (StringUtils.isBlank(compiled)) {
                    return NO_ROWS_SQL;
                }
                int baseOffset = params.size();
                String rebased = baseOffset == 0
                    ? compiled
                    : MARKER_PATTERN.matcher(compiled)
                        .replaceAll(m -> marker(baseOffset + Integer.parseInt(m.group(1))));
                params.addAll(localParams);
                return rebased;
            } catch (IllegalArgumentException ex) {
                return NO_ROWS_SQL;
            }
        }

        /**
         * 递归编译筛选树节点，深度仅按 GROUP 层数递增，叶子 RULE 沿用所在分组深度
         *
         * @param node  筛选树节点
         * @param depth 当前分组嵌套层数
         * @return {@link String} SQL 条件文本
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private String compileNode(FilterNode node, int depth) {
            // 1. 叶子规则直接编译，分组节点校验嵌套层数上限、逻辑连接符与非空子节点
            if (node == null) {
                throw new IllegalArgumentException("null filter node");
            }
            if ("RULE".equals(node.nodeType())) {
                return compileRule(node);
            }
            if (!"GROUP".equals(node.nodeType())) {
                throw new IllegalArgumentException("unsupported nodeType");
            }
            if (depth > MAX_DEPTH) {
                throw new IllegalArgumentException("filter depth exceeds limit");
            }
            if (ObjectUtils.isEmpty(node.children())) {
                throw new IllegalArgumentException("empty group");
            }
            String joiner = "OR".equalsIgnoreCase(node.logic()) ? " OR "
                : ("AND".equalsIgnoreCase(node.logic()) ? " AND " : null);
            if (joiner == null) {
                throw new IllegalArgumentException("invalid logic");
            }

            // 2. 递归编译全部子节点并按逻辑连接符拼接括号表达式
            List<String> parts = new ArrayList<>();
            for (FilterNode child : node.children()) {
                if (child == null) {
                    throw new IllegalArgumentException("null child node");
                }
                int childDepth = "GROUP".equals(child.nodeType()) ? depth + 1 : depth;
                String compiledChild = compileNode(child, childDepth);
                if (StringUtils.isNotBlank(compiledChild)) {
                    parts.add(Chars.LEFT_PAREN + compiledChild + Chars.RIGHT_PAREN);
                }
            }
            if (parts.isEmpty()) {
                throw new IllegalArgumentException("no effective conditions");
            }
            return parts.size() == 1 ? parts.getFirst() : String.join(joiner, parts);
        }

        /**
         * 编译单条叶子规则节点
         *
         * @param node 叶子规则节点
         * @return {@link String} SQL 原子条件
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private String compileRule(FilterNode node) {
            // 1. 校验单分支规则总数上限、字段白名单与列类型允许的操作符
            ruleCount++;
            if (ruleCount > MAX_RULES || StringUtils.isBlank(node.fieldKey()) || StringUtils.isBlank(node.operator())) {
                throw new IllegalArgumentException("invalid rule");
            }
            ColumnSpec spec = allowedColumns.get(node.fieldKey());
            if (spec == null) {
                throw new IllegalArgumentException("field not whitelisted");
            }
            String op = node.operator().trim().toUpperCase(Locale.ROOT);
            Set<String> allowedOps = spec.kind() == ScalarKind.INTEGER ? INTEGER_OPERATORS : STRING_OPERATORS;
            if (!allowedOps.contains(op)) {
                throw new IllegalArgumentException("operator not allowed");
            }

            // 2. 按操作符类型生成参数化 SQL 条件片段
            String columnRef = qualifier + Chars.DOT + spec.columnName();
            return switch (op) {
                case "IS_NULL" -> columnRef + " IS NULL";
                case "IS_NOT_NULL" -> columnRef + " IS NOT NULL";
                case "IS_EMPTY" -> Chars.LEFT_PAREN + columnRef + " IS NULL OR " + columnRef + " = ''" + Chars.RIGHT_PAREN;
                case "IS_NOT_EMPTY" -> Chars.LEFT_PAREN + columnRef + " IS NOT NULL AND " + columnRef + " <> ''" + Chars.RIGHT_PAREN;
                case "EQ" -> columnRef + " = " + bindScalar(spec.kind(), node.value());
                case "NE" -> columnRef + " <> " + bindScalar(spec.kind(), node.value());
                case "GT" -> columnRef + " > " + bindScalar(spec.kind(), node.value());
                case "GTE" -> columnRef + " >= " + bindScalar(spec.kind(), node.value());
                case "LT" -> columnRef + " < " + bindScalar(spec.kind(), node.value());
                case "LTE" -> columnRef + " <= " + bindScalar(spec.kind(), node.value());
                case "CONTAINS" -> columnRef + " LIKE " + bindLike(node.value(), true, true) + " ESCAPE '\\'";
                case "NOT_CONTAINS" -> columnRef + " NOT LIKE " + bindLike(node.value(), true, true) + " ESCAPE '\\'";
                case "STARTS_WITH" -> columnRef + " LIKE " + bindLike(node.value(), false, true) + " ESCAPE '\\'";
                case "ENDS_WITH" -> columnRef + " LIKE " + bindLike(node.value(), true, false) + " ESCAPE '\\'";
                case "BETWEEN" -> compileBetween(columnRef, spec.kind(), node.value(), false);
                case "NOT_BETWEEN" -> compileBetween(columnRef, spec.kind(), node.value(), true);
                case "IN" -> compileIn(columnRef, spec.kind(), node.value(), false);
                case "NOT_IN" -> compileIn(columnRef, spec.kind(), node.value(), true);
                default -> throw new IllegalArgumentException("unsupported operator");
            };
        }

        /**
         * 编译区间条件
         *
         * @param columnRef 列引用
         * @param kind      列标量类型
         * @param value     起止区间值
         * @param negated   是否取反
         * @return {@link String} BETWEEN 条件文本
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private String compileBetween(String columnRef, ScalarKind kind, Object value, boolean negated) {
            Object[] bounds = extractRange(value);
            Object start = convertScalar(kind, bounds[0]);
            Object end = convertScalar(kind, bounds[1]);
            String keyword = negated ? " NOT BETWEEN " : " BETWEEN ";
            return columnRef + keyword + bindRaw(start) + " AND " + bindRaw(end);
        }

        /**
         * 编译集合枚举条件
         *
         * @param columnRef 列引用
         * @param kind      列标量类型
         * @param value     值集合
         * @param negated   是否取反
         * @return {@link String} IN 条件文本
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private String compileIn(String columnRef, ScalarKind kind, Object value, boolean negated) {
            if (!(value instanceof Collection<?> rawItems) || rawItems.isEmpty() || rawItems.size() > MAX_MULTI_VALUES) {
                throw new IllegalArgumentException("invalid IN collection");
            }
            List<String> placeholders = new ArrayList<>(rawItems.size());
            for (Object item : rawItems) {
                placeholders.add(bindScalar(kind, item));
            }
            String keyword = negated ? " NOT IN (" : " IN (";
            return columnRef + keyword + String.join(", ", placeholders) + Chars.RIGHT_PAREN;
        }

        /**
         * 转义并绑定模糊匹配模式参数
         *
         * @param value            原始字符串值
         * @param leadingWildcard  是否加前缀通配符
         * @param trailingWildcard 是否加后缀通配符
         * @return {@link String} 占位标记
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private String bindLike(Object value, boolean leadingWildcard, boolean trailingWildcard) {
            String raw = String.valueOf(convertScalar(ScalarKind.STRING, value));
            String escaped = escapeLikeWildcards(raw);
            String pattern = (leadingWildcard ? "%" : "") + escaped + (trailingWildcard ? "%" : "");
            return bindRaw(pattern);
        }

        /**
         * 按目标列类型转换后加入参数表
         *
         * @param kind     列标量类型
         * @param rawValue 原始值
         * @return {@link String} 占位标记
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private String bindScalar(ScalarKind kind, Object rawValue) {
            return bindRaw(convertScalar(kind, rawValue));
        }

        /**
         * 追加单个绑定参数并返回对应占位标记
         *
         * @param value 已校验参数值
         * @return {@link String} 占位标记
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private String bindRaw(Object value) {
            int idx = localParams.size();
            localParams.add(value);
            return marker(idx);
        }

        /**
         * 构造占位标记文本
         *
         * @param index 参数下标
         * @return {@link String} 占位标记
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private static String marker(int index) {
            return MARKER_PREFIX + index + MARKER_SUFFIX;
        }

        /**
         * 将前端 JSON 值转为白名单列所需的整型或文本标量
         *
         * @param kind     列标量类型
         * @param rawValue 原始值
         * @return {@link Object} 转换后的标量参数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private static Object convertScalar(ScalarKind kind, Object rawValue) {
            if (rawValue == null) {
                throw new IllegalArgumentException("null value");
            }
            if (kind == ScalarKind.INTEGER) {
                if (rawValue instanceof Integer intVal) {
                    return intVal;
                }
                if (rawValue instanceof Number numVal) {
                    long longVal = numVal.longValue();
                    if (longVal < Integer.MIN_VALUE || longVal > Integer.MAX_VALUE) {
                        throw new IllegalArgumentException("integer overflow");
                    }
                    return (int) longVal;
                }
                if (rawValue instanceof String strVal && StringUtils.isNotBlank(strVal)) {
                    return Integer.parseInt(strVal.trim());
                }
                throw new IllegalArgumentException("invalid integer");
            }
            if (rawValue instanceof String strVal) {
                return strVal;
            }
            if (rawValue instanceof Number || rawValue instanceof Boolean) {
                return String.valueOf(rawValue);
            }
            throw new IllegalArgumentException("invalid string");
        }

        /**
         * 从列表或起止映射中提取区间端点
         *
         * @param value 区间对象
         * @return {@link Object} 长度为二的范围端点数组
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private static Object[] extractRange(Object value) {
            if (value instanceof List<?> list && list.size() == 2) {
                return new Object[]{list.get(0), list.get(1)};
            }
            if (value instanceof Map<?, ?> map && map.containsKey("start") && map.containsKey("end")) {
                return new Object[]{map.get("start"), map.get("end")};
            }
            throw new IllegalArgumentException("invalid range");
        }

        /**
         * 转义 LIKE 模式中的反斜杠与通配符
         *
         * @param input 原始输入字符串
         * @return {@link String} 转义后的安全文本
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-18
         */
        private static String escapeLikeWildcards(String input) {
            StringBuilder sb = new StringBuilder(input.length() + 4);
            for (int index = 0; index < input.length(); index++) {
                char ch = input.charAt(index);
                if (ch == '\\' || ch == '%' || ch == '_') {
                    sb.append('\\');
                }
                sb.append(ch);
            }
            return sb.toString();
        }
    }
}
