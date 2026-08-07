package com.yzh.aizhikuresourcebackend.domain.vo.picture;

import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

@Data
public class PictureVO implements Serializable {
  
    /**  
     * id  
     */  
    private Long id;  
  
    /**  
     * 图片 url  
     */  
    private String url;  
  
    /**  
     * 图片名称  
     */  
    private String name;  
  
    /**  
     * 简介  
     */  
    private String introduction;  
  
    /**  
     * 标签  
     */  
    private List<String> tags;
  
    /**  
     * 分类  
     */  
    private String category;

    /**
     * 分类id
     */
    private Long categoryId;

    /**  
     * 文件体积  
     */  
    private Long picSize;  
  
    /**  
     * 图片宽度  
     */  
    private Integer picWidth;  
  
    /**  
     * 图片高度  
     */  
    private Integer picHeight;  
  
    /**  
     * 图片比例  
     */  
    private Double picScale;  
  
    /**  
     * 图片格式  
     */  
    private String picFormat;  
  
    /**  
     * 用户 id  
     */  
    private Long userId;  
  
    /**  
     * 创建时间  
     */  
    private Date createTime;  
  
    /**  
     * 编辑时间  
     */  
    private Date editTime;
  
    /**  
     * 更新时间  
     */  
    private Date updateTime;  
  
    /**  
     * 创建用户信息  
     */  
    private UserVO user;

    /**
     * 缩略图 url
     */
    private String thumbnailUrl;

    /**
     * 空间id
     */
    private Long spaceId;

    /**
     * 主色调
     */
    private String picColor;

    /**
     * 可见性
     */
    private String visibility;         // private / shared

    /**
     * 审核状态：0=REVIEWING, 1=PASS, 2=REJECT
     */
    private Integer reviewStatus;

    /**
     * AI 系统用户 ID（seed_ai_system_user.sql；内容安全违规标记的审核人，仅内部判定用）
     */
    private static final long AI_SYSTEM_USER_ID = 1L;

    /**
     * ⚠️ 2026-08-07 前端共享申请提示用：内容安全违规标记（AI 系统用户审核拒绝）→ true，禁止申请共享。
     * 后端判定（不暴露审核人 ID，避免泄露 AI 审核身份）；人工拒绝的资源为 false（允许改后重审）。
     */
    private Boolean shareForbidden;

    /**
     * 公开时间
     */
    private Date publishTime;          // 审核通过后公开时间（对齐 Picture 字段）


    /**
     * 可达 路径
     */
    private String accessUrl;

    /**
     * 权限列表  新增--Sa-Token权限认证后，前端需要知道用户对图片有哪些权限，来决定是否展示编辑和删除按钮等操作按钮
     */
    private List<String> permissionList = new ArrayList<>();
  
    private static final long serialVersionUID = 1L;  
  
    /**  
     * 封装类转对象  
     */  
    public static Picture voToObj(PictureVO pictureVO) {
        if (pictureVO == null) {  
            return null;  
        }  
        Picture picture = new Picture();  
        BeanUtils.copyProperties(pictureVO, picture);
        // 类型不同，需要转换  
        picture.setTags(JSONUtil.toJsonStr(pictureVO.getTags()));
        return picture;  
    }  
  
    /**  
     * 对象转封装类  
     */  
    public static PictureVO objToVo(Picture picture) {  
        if (picture == null) {  
            return null;  
        }  
        PictureVO pictureVO = new PictureVO();
        BeanUtils.copyProperties(picture, pictureVO);
        // ⚠️ 2026-08-07：内容安全违规标记（reviewStatus=REJECT 且审核人为 AI 系统用户 1L）→ 禁止申请共享
        // 只暴露布尔标记，不暴露审核人 ID（ReviewServiceImpl.fillReviewInfo 同源判定）
        pictureVO.setShareForbidden(Objects.equals(picture.getReviewStatus(), ReviewStatusEnum.REJECT.getValue())
                && Objects.equals(picture.getReviewerId(), AI_SYSTEM_USER_ID));
        // 类型不同，需要转换
        pictureVO.setTags(JSONUtil.toList(picture.getTags(), String.class));  
        return pictureVO;  
    }  
}