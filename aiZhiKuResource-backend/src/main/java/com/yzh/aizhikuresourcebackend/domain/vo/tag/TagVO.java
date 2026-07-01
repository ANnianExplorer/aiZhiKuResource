package com.yzh.aizhikuresourcebackend.domain.vo.tag;

import com.yzh.aizhikuresourcebackend.domain.entity.Tag;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;

/**
 * 标签视图对象
 *
 * @author yzh
 * @since 2026-06-30
 */
@Data
public class TagVO implements Serializable {

    /**
     * 标签ID
     */
    private Long id;

    /**
     * 标签名称
     */
    private String name;

    /**
     * 标签图标URL
     */
    private String icon;

    /**
     * 标签颜色（HEX）
     */
    private String color;

    /**
     * 描述
     */
    private String description;

    /**
     * 资源数量
     */
    private Integer resourceCount;

    /**
     * 是否官方标签
     */
    private Integer isOfficial;

    private static final long serialVersionUID = 1L;

    /**
     * Tag 转 TagVO
     *
     * @param tag Tag
     * @return TagVO
     */
    public static TagVO tagToVO(Tag tag) {
        if (tag == null) {
            return null;
        }
        TagVO tagVO = new TagVO();
        BeanUtils.copyProperties(tag, tagVO);
        return tagVO;
    }
}