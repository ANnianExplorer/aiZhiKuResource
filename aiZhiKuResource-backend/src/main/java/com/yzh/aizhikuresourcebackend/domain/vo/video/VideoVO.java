package com.yzh.aizhikuresourcebackend.domain.vo.video;

import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * 视频 VO（返回给前端）
 * 命名对齐 PictureVO：用户字段用 user 不用 userVO
 * ⚠️ 不返回 hlsUrl（裸 HLS），播放必须通过云点播签名凭证 playTicket
 *
 * 注意：
 * - tags 来自 resource_tag 表，objToVo 不填充，由 getVideoVO() 单独查询
 * - hasLiked / hasFavorited 需要 viewerId 上下文，在 getVideoVO() 中按需填充
 */
@Data
public class VideoVO implements Serializable {
    private Long id;
    private Long userId;
    private Long spaceId;
    private Long categoryId;
    private String url;
    private String categoryName;       // 冗余字段，避免前端二次查（§17.9）
    private String title;
    private String description;
    private String thumbnailUrl;       // 封面图（CDN 或预签名 URL）
    private Long fileSize;
    private String fileFormat;         // mp4 / mov ...
    private Integer duration;          // 视频时长（秒）
    private Integer width;
    private Integer height;
    private String transcodeStatus;    // pending / processing / completed / failed
    private Integer reviewStatus;
    private String reviewMessage;      // 审核不通过时告知原因（对齐 Picture 字段）

    /**
     * AI 系统用户 ID（seed_ai_system_user.sql；内容安全违规标记的审核人，仅内部判定用）
     */
    private static final long AI_SYSTEM_USER_ID = 1L;

    /**
     * ⚠️ 2026-08-07 前端共享申请提示用：内容安全违规标记（AI 系统用户审核拒绝）→ true，禁止申请共享。
     * 后端判定（不暴露审核人 ID，避免泄露 AI 审核身份）；人工拒绝的资源为 false（允许改后重审）。
     */
    private Boolean shareForbidden;
    private String visibility;         // private / shared
    private Date publishTime;          // 审核通过后公开时间（对齐 Picture 字段）
    private Date createTime;
    private Date editTime;             // 对齐 PictureVO.editTime
    private Date updateTime;

    // 关联用户信息（字段名 user 对齐 PictureVO）
    private UserVO user;

    // 标签（resource_tag 关联表，需在 Service 中手动填充，不在 objToVo 里 copy）
    private List<TagVO> tags;

    // 空间权限列表（Sa-Token 空间 RBAC，对齐 PictureVO.permissionList）
    private List<String> permissionList = new ArrayList<>();

//    // 互动计数（P1 引入 InteractionCountService 后填充，默认 0）
//    private Integer viewCount;
//    private Integer likeCount;
//    private Integer favoriteCount;
//    private Integer commentCount;

//    // 当前用户视角状态（需 viewerId，游客默认 false）
//    private Boolean hasLiked;
//    private Boolean hasFavorited;

    // 🔀 策略通用播放 URL（FFmpeg/CI → CDN 直链或时间戳鉴权，VOD → PSign 凭证）
    //    仅 transcodeStatus=completed 时下发，前端按 transcodeMode 选择播放器
    private String playUrl;
    // 转码策略标识：ffmpeg / vod / cos-ci（前端据此选择 hls.js 或 TCPlayer）
    private String transcodeMode;

    // ── 以下两个为 VOD 模式专用（FFmpeg/CI 模式为 null） ──
    /** 云点播签名播放凭证（与 playUrl 含义相同，仅 VOD 策略填充） */
    private String playTicket;
    /** 云点播 fileId（前端 TCPlayer SDK 需要此字段，来自 transcodeTaskId） */
    private String vodFileId;

    private static final long serialVersionUID = 1L;

    /**
     * 实体 → VO 基础字段转换
     * tags / user / permissionList / hasLiked / hasFavorited 需在 Service 中额外填充
     * vodFileId 从 transcodeTaskId 映射（两者在 VOD 场景下含义等价）
     */
    public static VideoVO objToVo(Video video) {
        if (video == null) return null;
        VideoVO vo = new VideoVO();
        BeanUtils.copyProperties(video, vo);
        // ⚠️ 2026-08-07：内容安全违规标记（reviewStatus=REJECT 且审核人为 AI 系统用户 1L）→ 禁止申请共享
        // 只暴露布尔标记，不暴露审核人 ID（ReviewServiceImpl.fillReviewInfo 同源判定）
        vo.setShareForbidden(Objects.equals(video.getReviewStatus(), ReviewStatusEnum.REJECT.getValue())
                && Objects.equals(video.getReviewerId(), AI_SYSTEM_USER_ID));
        // transcodeTaskId 即云点播的 fileId，前端 TCPlayer 需要
        vo.setVodFileId(video.getTranscodeTaskId());
        // tags 存在 resource_tag 表，不在实体里，由 Service 负责填充
        return vo;
    }
}