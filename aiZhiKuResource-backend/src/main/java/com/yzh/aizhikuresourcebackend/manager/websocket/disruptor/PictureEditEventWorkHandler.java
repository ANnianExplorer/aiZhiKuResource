package com.yzh.aizhikuresourcebackend.manager.websocket.disruptor;

import com.lmax.disruptor.WorkHandler;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.manager.websocket.PictureEditHandler;
import com.yzh.aizhikuresourcebackend.manager.websocket.enums.PictureEditMessageTypeEnum;
import com.yzh.aizhikuresourcebackend.manager.websocket.model.PictureEditRequestMessage;
import com.yzh.aizhikuresourcebackend.manager.websocket.model.PictureEditResponseMessage;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

/**
 * 图片处理事件处理器 ---> 消费者，负责处理图片编辑事件
 * 它的作用就是将不同类型的消息分发到对应的处理器中
 *
 * @author yzh
 * @since 2026/5/9
 */
@Slf4j
@Component
public class PictureEditEventWorkHandler implements WorkHandler<PictureEditEvent> {

    @Resource
    private PictureEditHandler pictureEditHandler;

    @Resource
    private UserService userService;

    @Override
    public void onEvent(PictureEditEvent event) throws Exception {
        log.info("图片处理事件处理器开始处理图片编辑事件");
        // 获取参数
        PictureEditRequestMessage pictureEditRequestMessage = event.getPictureEditRequestMessage();
        WebSocketSession session = event.getSession();
        User user = event.getUser();
        Long pictureId = event.getPictureId();

        // 拿到处理类型（先判空，避免未知 type 在 switch 中触发 NullPointerException）
        String type = pictureEditRequestMessage.getType();
        PictureEditMessageTypeEnum editMessageTypeEnum = PictureEditMessageTypeEnum.getEnumByValue(type);
        if (editMessageTypeEnum == null) {
            sendUnknownTypeError(session, user, type);
            return;
        }

        switch (editMessageTypeEnum) {
            case ENTER_EDIT -> pictureEditHandler.handleEnterEditMessage(pictureEditRequestMessage, session, user, pictureId);
            case EDIT_ACTION -> pictureEditHandler.handleEditActionMessage(pictureEditRequestMessage, session, user, pictureId);
            case EXIT_EDIT -> pictureEditHandler.handleExitEditMessage(pictureEditRequestMessage, session, user, pictureId);
            default -> sendUnknownTypeError(session, user, type);
        }
    }

    /**
     * 响应未知消息类型错误（复用 PictureEditHandler 全局 ObjectMapper 序列化与安全发送）
     */
    private void sendUnknownTypeError(WebSocketSession session, User user, String type) throws Exception {
        PictureEditResponseMessage responseMessage = new PictureEditResponseMessage();
        responseMessage.setType(PictureEditMessageTypeEnum.ERROR.getValue());
        responseMessage.setUser(userService.getUserVO(user));
        responseMessage.setMessage("未知的消息类型: " + type);
        pictureEditHandler.sendToSession(session, responseMessage);
    }

}