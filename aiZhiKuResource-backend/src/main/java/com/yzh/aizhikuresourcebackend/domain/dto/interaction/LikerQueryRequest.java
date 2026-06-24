package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 点赞用户列表查询请求
 *
 * @author yzh
 * @since 2026/6/23
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class LikerQueryRequest extends PageRequest implements Serializable {
    @NotBlank(message = "资源类型不能为空")
    private String targetType;

    @NotNull(message = "资源ID不能为空")
    private Long targetId;

    private static final long serialVersionUID = 1L;
}