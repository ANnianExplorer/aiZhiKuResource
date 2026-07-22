package com.yzh.aizhikuresourcebackend.domain.dto.video;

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
 * @since 2026/7/21
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class VideoQueryRequest extends PageRequest implements Serializable {


    /**
     * id
     */
    private Long id;

    /** 标题模糊搜索 */
    @Size(max = 50)
    private String title;

    private String searchText;

    private String fileFormat;       // mp4 / avi / mov / mkv / wmv / flv

    private Long categoryId;

    private List<String> tags;       // todo 按标签 ID 过滤（AND 关系） 暂时先沿用 PictureQueryRequest.tags的写法 List<String> tags; 后面考虑是否要改成 List<Long> tags;

    private Integer reviewStatus;

    private Long spaceId;

    private String visibility;       // private / shared / team

    private String transcodeStatus;    // pending / processing / completed / failed

    private String transcodeMode;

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