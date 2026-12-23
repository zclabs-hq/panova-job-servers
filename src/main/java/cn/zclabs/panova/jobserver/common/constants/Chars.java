/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 调度服务常用字符常量
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Chars {

    /**
     * 空字符串
     */
    public static final String EMPTY = "";

    /**
     * 单个空格
     */
    public static final String SPACE = " ";

    /**
     * 竖线分隔符
     */
    public static final String PIPE = "|";

    /**
     * 逗号分隔符
     */
    public static final String COMMA = ",";

    /**
     * 英文冒号
     */
    public static final String COLON = ":";

    /**
     * 分号与空格连接符
     */
    public static final String SEMICOLON_SPACE = "; ";

    /**
     * 中文全角冒号，用于中文提示文本中的标签分隔
     */
    public static final String FULL_WIDTH_COLON = "：";

    /**
     * 英文斜杠
     */
    public static final String SLASH = "/";

    /**
     * 英文句点
     */
    public static final String DOT = ".";

    /**
     * 下划线
     */
    public static final String UNDERSCORE = "_";

    /**
     * 星号
     */
    public static final String ASTERISK = "*";

    /**
     * 中文顿号或空值占位符
     */
    public static final String PLACEHOLDER = "-";

    /**
     * 左括号
     */
    public static final String LEFT_PAREN = "(";

    /**
     * 右括号
     */
    public static final String RIGHT_PAREN = ")";

    /**
     * 换行符（LF）
     */
    public static final String NEWLINE = "\n";

    /**
     * 回车符（CR）
     */
    public static final String CARRIAGE_RETURN = "\r";
}
