package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.service.review.AuditableResource;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 视频资源表
 *
 * @TableName video
 */
@TableName(value = "video")
@Data
public class Video implements Serializable, AuditableResource {
    /**
     * 主键ID
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 上传者ID
     */
    private Long userId;

    /**
     * 所属空间ID
     */
    private Long spaceId;

    /**
     * 分类ID
     */
    private Long categoryId;

    /**
     * 视频标题
     */
    private String title;

    /**
     * 视频描述
     */
    private String description;

    /**
     * COS 原始文件 key（上传后填充）
     */
    private String url;

    /**
     * HLS m3u8 播放列表 COS key（转码后填充）
     */
    private String hlsUrl;

    /**
     * 封面图 URL（FFmpeg 截帧后上传 COS）
     */
    private String thumbnailUrl;

    /**
     * 原始文件大小（字节）
     */
    private Long fileSize;

    /**
     * 原始格式：mp4/avi/mov/mkv/wmv/flv
     */
    private String fileFormat;

    /**
     * 文件 MD5（秒传去重用）
     */
    private String fileMd5;

    /**
     * 视频宽度
     */
    private Integer width;

    /**
     * 视频高度
     */
    private Integer height;

    /**
     * 时长（秒）
     */
    private Integer duration;

    /**
     * 码率（kbps）
     */
    private Integer bitrate;

    /**
     * 转码重试次数（≥3 标记 failed）
     */
    private Integer retryCount;

    /**
     * pending/processing/completed/failed
     */
    private String transcodeStatus;

    /**
     * 转码策略：ffmpeg / vod / cos-ci
     */
    private String transcodeMode;

    /**
     * 转码任务标识（FFmpeg 用 UUID，VOD 用 fileId）
     */
    private String transcodeTaskId;

    /**
     * 标签数组
     */
    private Object tags;

    /**
     * 扩展元数据（编码格式/帧率等）
     */
    private Object metadata;

    /**
     * private/team/shared
     */
    private String visibility;

    /**
     * 0=待审核 1=通过 2=拒绝
     */
    private Integer reviewStatus;

    /**
     * 审核备注
     */
    private String reviewMessage;

    /**
     * 审核人ID
     */
    private Long reviewerId;

    /**
     * 审核时间
     */
    private Date reviewTime;

    /**
     * 发布时间
     */
    private Date publishTime;

    /**
     * 播放量
     */
    private Integer viewCount;

    /**
     * 下载量
     */
    private Integer downloadCount;

    /**
     * 是否置顶
     */
    private Integer isTop;

    /**
     * 是否精选
     */
    private Integer isFeatured;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 修改时间
     */
    private Date editTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 是否删除
     */
    @TableLogic
    private Integer isDelete;

    private static final long serialVersionUID = 1L;


    //  ------------------------- AuditableResource 接口实现 -------------------------
    @Override public ResourceTypeEnum getTargetType() {
        return ResourceTypeEnum.DOCUMENT;
    }
    @Override public Long getTargetId() {
        return this.getId();
    }
}