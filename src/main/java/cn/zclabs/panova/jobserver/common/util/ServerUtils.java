/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.common.util;

import cn.zclabs.panova.jobserver.common.constants.Chars;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 调度服务通用 JSON 与摘要工具
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ServerUtils {

    /**
     * 共享 JSON 映射器
     */
    private static final JsonMapper MAPPER = JsonMapper.builder()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .build();

    /**
     * 序列化对象为 JSON 字符串
     *
     * @param value 待序列化对象
     * @return {@link String} JSON 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception ex) {
            log.error("JSON 序列化失败: type={}", value.getClass().getSimpleName(), ex);
            return null;
        }
    }

    /**
     * 反序列化 JSON 字符串
     *
     * @param json JSON 文本
     * @param type 目标类型
     * @param <T>  目标泛型
     * @return {@code T} 绑定结果，失败返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static <T> T fromJson(String json, Class<T> type) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return MAPPER.readValue(json, type);
        } catch (Exception ex) {
            log.warn("JSON 反序列化失败: target={}, errorType={}", type.getSimpleName(), ex.getClass().getName());
            return null;
        }
    }

    /**
     * 计算令牌的 UTF-8 SHA-256 小写十六进制摘要
     *
     * @param token 明文令牌
     * @return {@link String} 64 位摘要，空白入参返回空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String sha256Hex(String token) {
        if (StringUtils.isBlank(token)) {
            return Chars.EMPTY;
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }
}
