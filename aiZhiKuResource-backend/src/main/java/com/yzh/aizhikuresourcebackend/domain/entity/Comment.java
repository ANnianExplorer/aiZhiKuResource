package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 评论表（逻辑删除）
 * @TableName comment
 */
@TableName(value ="comment")
@Data
public class Comment implements Serializable {
    /**
     * 评论ID
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 资源类型：picture/document/video
     */
    private String targetType;

    /**
     * 资源ID
     */
    private Long targetId;

    /**
     * 评论者ID
     */
    private Long userId;

    /**
     * 评论文本内容
     */
    private String content;

    /**
     * 内容格式：text/markdown/html
     */
    private String contentFormat;

    /**
     * 评论附带图片URL列表（最多3张，单张≤2MB）
     */
    private Object images;

    /**
     * 父评论ID（一级回复，指向本表）
     */
    private Long parentId;

    /**
     * 根评论ID（顶级评论自身ID，便于查询整棵树）
     */
    private Long rootId;

    /**
     * 回复目标用户ID
     */
    private Long replyToUserId;

    /**
     * 回复目标评论ID
     */
    private Long replyToCommentId;

    /**
     * 嵌套深度：0=顶级 1=一级回复 2=二级回复（最大2）
     */
    private Integer depth;

    /**
     * 点赞数
     */
    private Integer likeCount;

    /**
     * 回复数（直接子评论数，定时校准）
     */
    private Integer replyCount;

    /**
     * 是否置顶：0=否 1=是
     */
    private Integer isTop;

    /**
     * 是否精选：0=否 1=是
     */
    private Integer isFeatured;

    /**
     * 是否已编辑：0=否 1=是
     */
    private Integer isEdited;

    /**
     * 编辑次数
     */
    private Integer editCount;

    /**
     * 最后编辑时间
     */
    private Date editTime;

    /**
     * 状态：0=待审核 1=已通过 2=已拒绝 3=已隐藏
     */
    private Integer status;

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
     * 被举报次数
     */
    private Integer reportCount;

    /**
     * 来源：web/ios/android/api
     */
    private String source;

    /**
     * 评论者IP地址
     */
    private String ip;

    /**
     * 浏览器UA
     */
    private String userAgent;

    /**
     * 热度分数（计算公式见定时任务）
     */
    private Long hotScore;

    /**
     * 评论时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 是否删除：0=否 1=是
     */
    @TableLogic
    private Integer isDelete;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}