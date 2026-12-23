/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.application.guard;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

/**
 * 保留 XXL-JOB Admin XssUtil 对分组与代码备注的脚本标记校验规则
 *
 * @author xuxueli, payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JobMarkupGuard {

    /**
     * 原管理端 XssUtil 的十类危险标记，保持匹配语义
     */
    private static final Pattern[] FORBIDDEN = {
        pattern("<(no)?script[^>]*>.*?</(no)?script>", Pattern.DOTALL),
        pattern("javascript:", 0),
        pattern("vbscript:", 0),
        pattern("on(load|error|click|mouseover|focus|blur|submit|change|input)\\s*=", 0),
        pattern("eval\\s*\\(", 0),
        pattern("expression\\s*\\(", 0),
        pattern("url\\s*\\(", 0),
        pattern("<iframe[^>]*>", 0),
        pattern("<object[^>]*>", 0),
        pattern("<embed[^>]*>", 0)
    };

    /**
     * 判断用户可编辑的标识或备注是否含原版拒绝的标记
     *
     * @param value 待检查文本
     * @return {@code boolean} 是否命中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public static boolean containsForbiddenMarkup(String value) {
        if (StringUtils.isEmpty(value)) {
            return false;
        }
        for (Pattern rule : FORBIDDEN) {
            if (rule.matcher(value).find()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 每条规则保留原版大小写不敏感匹配
     *
     * @param text  正则表达式
     * @param flags 附加标志
     * @return {@link Pattern} 编译后的规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    private static Pattern pattern(String text, int flags) {
        return Pattern.compile(text, Pattern.CASE_INSENSITIVE | flags);
    }
}
