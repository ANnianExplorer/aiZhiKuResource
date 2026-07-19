package com.yzh.aizhikuresourcebackend.domain.dto.document;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 分页查询
 * 对齐 PictureQueryRequest extends PageRequest 的写法
 *
 * @author yzh
 * @since 2026/7/7
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class DocumentQueryRequest extends PageRequest implements Serializable {

    /**
     * id
     */
    private Long id;

    /** 标题模糊搜索 */
    @Size(max = 50)
    private String title;

    /** 通用搜索词（同时搜标题+描述，对齐 PictureQueryRequest.searchText） */
    private String searchText;

    private String fileFormat;       // pdf / docx / xlsx ...

    private Long categoryId;

    private List<String> tags;       // todo 按标签 ID 过滤（AND 关系） 暂时先沿用 PictureQueryRequest.tags的写法 List<String> tags; 后面考虑是否要改成 List<Long> tags;

    private Integer reviewStatus;

    private Long spaceId;

    private String visibility;       // private / shared / team

    private Long userId;             // 管理员查任意用户；用户端后端强制注入当前用户 ID

    private Date startTime;

    private Date endTime;

    /**
     * 限定符，用来判断查询的是公共图库，还是私有空间
     */
    private boolean bePublic;

    /**
     * 限定符，用来判断查询的是公开图库，还是私有空间
     */
    private boolean beSpace;

    private static final long serialVersionUID = 1L;
}