/*
 * Copyright (c) 2015-present, xuxueli (XXL-JOB).
 * Modifications Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * Based on XXL-JOB 3.5.0 Admin; modified for Panova Job Server.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.persistence.dataobject;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import cn.zclabs.panova.jobserver.common.constants.Chars;
import com.xxl.tool.core.StringTool;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import java.util.Date;
import java.util.List;

/**
 * 执行器分组的持久化记录
 *
 * @author xuxueli
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@TableName(value = "xxl_job_group", schema = "public")
@Getter
@Setter
public class JobExecutorDO {

    /**
     * 记录主键
     */
    @TableId(type = IdType.AUTO)
    private Integer id;
    /**
     * 执行器应用名称
     */
    private String appName;
    /**
     * 执行器显示名称
     */
    private String name;
    /**
     * 地址来源，0 自动注册、1 手动录入
     */
    private int addressType;
    /**
     * 逗号分隔的执行器地址
     */
    private String addressList;
    /**
     * 执行器通信令牌，调度端与该分组执行器双向请求时校验
     */
    private String accessToken;
    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 配置版本号，自动注册刷新地址不递增
     */
    private Integer version;

    /**
     * 从地址列表解析的在线节点
     */
    @TableField(exist = false)
    @Setter(AccessLevel.NONE)
    private List<String> registryList;

    /**
     * 手动指定地址时丢弃之前解析的节点列表
     *
     * @param addressList 逗号分隔的执行器地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public void setAddressList(String addressList) {
        this.addressList = addressList;
        this.registryList = null;
    }

    /**
     * 从当前地址列表解析执行器节点，保留原生懒加载行为
     *
     * @return {@link List} 执行器节点地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    public List<String> getRegistryList() {
        if (registryList == null && StringTool.isNotBlank(addressList)) {
            registryList = StringTool.split(addressList, Chars.COMMA);
        }
        return registryList;
    }

}
