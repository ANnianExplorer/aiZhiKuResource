package com.yzh.aizhikuresourcebackend.domain.dto.sensitive;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 查询敏感词请求 -- 管理员
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class QuerySensitiveWordRequest extends PageRequest implements Serializable {
    /**
     * id
     */
    private Long id;

//    /**
//     * 敏感词
//     */
//    private String word;

    /**
     * 1=直接拒绝 2=替换放行
     */
    private Integer strategy;

    /**
     * 1=启用 0=停用
     */
    private Integer status;

    /**
     * 模糊查询字段
     */
    private String searchText;

    /**
     * 创建时间
     */
    private Date startTime;

    /**
     * 修改时间
     */
    private Date endTime;

    private static final long serialVersionUID = 1L;
}