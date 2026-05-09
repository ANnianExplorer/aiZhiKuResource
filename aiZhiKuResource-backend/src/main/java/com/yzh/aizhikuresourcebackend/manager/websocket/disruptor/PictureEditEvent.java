package com.yzh.aizhikuresourcebackend.manager.websocket.disruptor;

import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.manager.websocket.model.PictureEditRequestMessage;
import lombok.Data;
import org.springframework.web.socket.WebSocketSession;

/**
 * 图片编辑事件
 * 事件是 Disruptor 执行的核心单位
 * 充当了上下文容器，图片协同编辑所有处理消息所需的数据都被封装在其中
 *
 * @author yzh
 * @since 2026/5/9
 */
@Data
public class PictureEditEvent {

    /**
     * 消息
     */
    private PictureEditRequestMessage pictureEditRequestMessage;

    /**
     * 当前用户的 session
     */
    private WebSocketSession session;

    /**
     * 当前用户
     */
    private User user;

    /**
     * 图片 id
     */
    private Long pictureId;

}