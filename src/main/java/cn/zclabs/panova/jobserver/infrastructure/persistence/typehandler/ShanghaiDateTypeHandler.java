/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.typehandler;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;

import java.sql.*;
import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

/**
 * 按上海时区读写任务表中不带时区的日期时间，数据库列类型为 {@code timestamp without time zone}
 * 每次数据库调用单独指定时区，不修改主应用的默认时区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@MappedTypes(Date.class)
@MappedJdbcTypes(value = JdbcType.TIMESTAMP, includeNullJdbcType = true)
public class ShanghaiDateTypeHandler extends BaseTypeHandler<Date> {

    /**
     * 任务调度与历史数据固定使用的时区
     */
    private static final TimeZone SHANGHAI = TimeZone.getTimeZone("Asia/Shanghai");

    /**
     * 以上海时间写入任务表时间戳
     *
     * @param statement JDBC 预编译语句
     * @param index     参数序号
     * @param value     Java 时间点
     * @param jdbcType  目标 JDBC 类型
     * @throws SQLException JDBC 写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Override
    public void setNonNullParameter(PreparedStatement statement, int index, Date value, JdbcType jdbcType)
        throws SQLException {
        statement.setTimestamp(index, new Timestamp(value.getTime()), shanghaiCalendar());
    }

    /**
     * 按上海时间读取具名列
     *
     * @param resultSet  查询结果
     * @param columnName 列名
     * @return {@link Date} 时间点，数据库值为空时返回 null
     * @throws SQLException JDBC 读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Override
    public Date getNullableResult(ResultSet resultSet, String columnName) throws SQLException {
        return resultSet.getTimestamp(columnName, shanghaiCalendar());
    }

    /**
     * 按上海时间读取序号列
     *
     * @param resultSet   查询结果
     * @param columnIndex 列序号
     * @return {@link Date} 时间点，数据库值为空时返回 null
     * @throws SQLException JDBC 读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Override
    public Date getNullableResult(ResultSet resultSet, int columnIndex) throws SQLException {
        return resultSet.getTimestamp(columnIndex, shanghaiCalendar());
    }

    /**
     * 按上海时间读取存储过程参数
     *
     * @param statement   JDBC 存储过程语句
     * @param columnIndex 列序号
     * @return {@link Date} 时间点，数据库值为空时返回 null
     * @throws SQLException JDBC 读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @Override
    public Date getNullableResult(CallableStatement statement, int columnIndex) throws SQLException {
        return statement.getTimestamp(columnIndex, shanghaiCalendar());
    }

    /**
     * 每次数据库调用都创建独立的日历对象，避免共享可变状态
     *
     * @return {@link Calendar} 上海时区日历
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    private static Calendar shanghaiCalendar() {
        return Calendar.getInstance(SHANGHAI);
    }
}
