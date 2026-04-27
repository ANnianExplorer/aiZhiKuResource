package com.yzh.aizhikuresourcebackend.domain.dto.picture.aliKuoTu;

import com.yzh.aizhikuresourcebackend.api.aliyun.model.CreateOutPaintingTaskRequest;
import lombok.Data;

import java.io.Serializable;

/**
 * 创建图片扩图任务请求类
 *
 * @author yzh
 * @since 2026/4/27
 **/
@Data
public class CreatePictureOutPaintingTaskRequest implements Serializable {

    /**
     * 图片 id
     */
    private Long pictureId;

    /**
     * 扩图参数
     */
    private CreateOutPaintingTaskRequest.Parameters parameters;

    private static final long serialVersionUID = 1L;
}