package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 视频资源表
 * @TableName video
 */
@TableName(value ="video")
@Data
public class Video implements Serializable {
    /**
     * id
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
     * 视频存储URL（原始文件或HLS主播放列表）
     */
    private String url;

    /**
     * HLS 播放列表 URL（m3u8）
     */
    private String hlsUrl;

    /**
     * 封面图URL
     */
    private String thumbnailUrl;

    /**
     * 原始文件大小(字节)
     */
    private Long fileSize;

    /**
     * 原始格式：mp4/avi/mov/mkv
     */
    private String fileFormat;

    /**
     * 视频宽度
     */
    private Integer width;

    /**
     * 视频高度
     */
    private Integer height;

    /**
     * 时长(秒)
     */
    private Integer duration;

    /**
     * 码率(kbps)
     */
    private Integer bitrate;

    /**
     * 转码状态：pending/processing/completed/failed
     */
    private String transcodeStatus;

    /**
     * 云点播任务ID
     */
    private String transcodeTaskId;

    /**
     * 标签数组
     */
    private Object tags;

    /**
     * 主色调（封面提取）
     */
    private String color;

    /**
     * 扩展元数据（编码格式、帧率等）
     */
    private Object metadata;

    /**
     * 可见性：private/team/shared
     */
    private String visibility;

    /**
     * 审核状态：0=待审核 1=通过 2=拒绝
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
}