package com.yzh.aizhikuresourcebackend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 上传准入配置（任务 1：把上传费用挡在文件处理前）。
 *
 * <p>额度均为首发灰度初值：普通用户北京时间自然日内跨空间合计
 * 图片 5 张、文档 2 份、受邀视频 1 条；全站每日原文件合计 200 MiB。
 * 所有开关关闭时行为退回“不限制”，用于线上紧急放行。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Data
@Component
@ConfigurationProperties(prefix = "upload-admission")
public class ResourceAdmissionProperties {

    /** 总开关；false 时完全跳过准入（仅限紧急放行）。 */
    private boolean enabled = true;

    /** 分类型投稿开关（对应回退方案：按类型关闭服务端投稿）。 */
    private boolean pictureEnabled = true;

    private boolean documentEnabled = true;

    private boolean videoEnabled = true;

    /** URL 导图首发只给管理员；关闭后所有登录用户可用。 */
    private boolean urlImportAdminOnly = true;

    /** 预占超过该秒数仍未结算，视为超时预占，允许同一请求 ID 恢复。 */
    private int staleReservationSeconds = 600;

    private Limits limits = new Limits();

    private Daily daily = new Daily();

    private RateLimit rateLimit = new RateLimit();

    private Video video = new Video();

    /**
     * 单文件与内容量限制。
     */
    @Data
    public static class Limits {

        /** 图片单文件上限：5 MiB。 */
        private long pictureMaxBytes = 5L * 1024 * 1024;

        /** 文档单文件上限：5 MiB。 */
        private long documentMaxBytes = 5L * 1024 * 1024;

        /** 视频单文件上限：20 MiB。 */
        private long videoMaxBytes = 20L * 1024 * 1024;

        /** 视频时长上限：120 秒。 */
        private int videoMaxDurationSeconds = 120;

        /** 首发允许的新文档格式；存量 doc/docx/md 保留读取能力。 */
        private List<String> documentAllowedFormats = new ArrayList<>(List.of("pdf", "txt"));

        /** PDF 页数上限（解析器随任务 3 引入后生效）。 */
        private int documentMaxPages = 20;

        /** TXT 字数上限（解析器随任务 3 引入后生效）。 */
        private int documentMaxWords = 20000;
    }

    /**
     * 每日硬额度。
     */
    @Data
    public static class Daily {

        private int pictureCount = 5;

        private int documentCount = 2;

        private int videoCount = 1;

        /** 全站每日上传原文件合计：200 MiB。 */
        private long siteBytes = 200L * 1024 * 1024;

        /** 全站每日新增公开文档申请：10 份。 */
        private int siteDocumentApplications = 10;

        /** 全站每日新增公开视频申请：3 条。 */
        private int siteVideoApplications = 3;
    }

    /**
     * 短期频率限制（Redis 原子固定窗口）。
     */
    @Data
    public static class RateLimit {

        private boolean enabled = true;

        /** 每账号每分钟最大尝试次数。 */
        private int userLimit = 5;

        /** 每可信客户端 IP 每分钟最大尝试次数。 */
        private int ipLimit = 20;

        private int windowSeconds = 60;

        /**
         * 可信代理的 remoteAddr 正则；命中时才读取 X-Forwarded-For。
         *
         * <p>为空表示不信任任何转发头；禁止配置为 {@code .*}。
         */
        private String trustedProxyRegex = "";
    }

    /**
     * 视频投稿与时长探测。
     */
    @Data
    public static class Video {

        /** 视频首发仅对受邀用户开放（管理员始终可用）。 */
        private boolean inviteOnly = true;

        /** 受邀用户 ID 名单；空表示仅管理员。 */
        private List<Long> invitedUserIds = new ArrayList<>();

        /** 是否在预占前用 ffprobe 核实时长；false 时跳过（应急回退）。 */
        private boolean durationCheckEnabled = true;

        /** ffprobe 超时秒数。 */
        private int probeTimeoutSeconds = 10;

        public void setInvitedUserIds(List<Long> invitedUserIds) {
            this.invitedUserIds = invitedUserIds == null
                    ? new ArrayList<>()
                    : invitedUserIds.stream().filter(Objects::nonNull).toList();
        }
    }
}
