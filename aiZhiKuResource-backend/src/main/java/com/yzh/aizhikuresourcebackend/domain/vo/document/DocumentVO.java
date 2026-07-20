package com.yzh.aizhikuresourcebackend.domain.vo.document;

import com.yzh.aizhikuresourcebackend.domain.entity.Document;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 文档 VO（返回给前端，URL 已替换为安全链接）
 * 命名对齐 PictureVO：用户字段用 user 不用 userVO
 *
 * 注意：
 * - tags 字段来自 resource_tag 关联表，不在 Document 实体里，
 *   objToVo 静态方法不会填充，需在 DocumentServiceImpl.getDocumentVO() 中单独查询填充
 * - hasLiked / hasFavorited 需要 viewerId 上下文，同样在 getDocumentVO() 中按需填充
 *
 * @author yzh
 * @since 2026/7/7
 */
@Data
public class DocumentVO implements Serializable {
    private Long id;
    private Long userId;
    private Long spaceId;
    private Long categoryId;
    private String categoryName;      // 冗余字段，避免前端再查（§17.9）
    private String title;
    private String description;
    private String url;               // 用户端 VO 不返回；仅服务端内部使用 COS 存储路径
    private String previewUrl;        // 用户端 VO 不返回；预览走 GET /document/preview/url
    private String thumbnailUrl;
    private Long fileSize;
    private String fileFormat;
    private Integer pageCount;
    private Integer wordCount;
    private Integer reviewStatus;
    private String reviewMessage;     // 审核不通过时告知用户原因（对齐 Picture 字段）
    private String visibility;        // private / shared
    private Date publishTime;         // 通过审核后公开时间（对齐 Picture 字段）
    private Date createTime;
    private Date editTime;            // 用户最后编辑时间（对齐 PictureVO.editTime）
    private Date updateTime;

    // 关联用户信息（头像/昵称），字段名 user 对齐 PictureVO
    private UserVO user;

    // 标签（从 resource_tag 关联表查，不做 BeanUtils.copy，需手动填充）
    private List<TagVO> tags;

    // 空间权限列表（Sa-Token 空间 RBAC，对齐 PictureVO.permissionList）
    private List<String> permissionList = new ArrayList<>();

//    // 互动计数（P1 引入 InteractionCountService 后填充，默认 0）
//    private Integer viewCount;
//    private Integer likeCount;
//    private Integer favoriteCount;
//    private Integer commentCount;
//
//    // 当前用户视角状态（需 viewerId，游客默认 false，在 getDocumentVO 中按需填充）
//    private Boolean hasLiked;
//    private Boolean hasFavorited;

    private static final long serialVersionUID = 1L;

    /**
     * 实体 → VO 基础字段转换（仅 copy 实体里存在的字段）
     * tags / user / permissionList / hasLiked / hasFavorited 需在 Service 中额外填充
     */
    public static DocumentVO objToVo(Document doc) {
        if (doc == null) return null;
        DocumentVO vo = new DocumentVO();
        BeanUtils.copyProperties(doc, vo);
        // tags 存在 resource_tag 表，不在实体里，不 copy，由 Service 负责填充
        return vo;
    }
}