package com.yzh.aizhikuresourcebackend.domain.dto.video;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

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


    private static final long serialVersionUID = 1L;
}