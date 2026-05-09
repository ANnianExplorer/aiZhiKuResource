package com.yzh.aizhikuresourcebackend.manager.websocket;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.manager.websocket.disruptor.PictureEditEventProducer;
import com.yzh.aizhikuresourcebackend.manager.websocket.enums.PictureEditActionEnum;
import com.yzh.aizhikuresourcebackend.manager.websocket.enums.PictureEditMessageTypeEnum;
import com.yzh.aizhikuresourcebackend.manager.websocket.model.PictureEditRequestMessage;
import com.yzh.aizhikuresourcebackend.manager.websocket.model.PictureEditResponseMessage;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


/**
 * 图片编辑处理器
 * 定义 WebSocket 处理器类，在连接成功、连接关闭、接收到客户端消息时进行相应的处理
 * 可以实现 TextWebSocketHandler 接口，这样就能以字符串 (JSON) 的方式发送和接受消息了
 *
 * @author yzh
 * @since 2026/5/9
 */
@Component
public class PictureEditHandler extends TextWebSocketHandler {

    @Resource
    private UserService userService;

    @Resource
    @Lazy
    private PictureEditEventProducer pictureEditEventProducer;

    // 每张图片的编辑状态，key: pictureId, value: 当前正在编辑的用户 ID
    private final Map<Long, Long> pictureEditingUsers = new ConcurrentHashMap<>();

    /**
     * 注意，由于可能同时有多个 WebSocket 客户端建立连接和发送消息，
     * 集合要使用并发包（JUC）中的 `ConcurrentHashMap`，来保证线程安全
     */

    // 保存所有连接的会话，key: pictureId, value: 用户会话集合
    private final Map<Long, Set<WebSocketSession>> pictureSessions = new ConcurrentHashMap<>();

    /**
     * 连接成功时调用
     * 是通知创建连接成功
     *
     * @param session WebSocketSession
     * @throws Exception 抛出异常
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        // 1. 保存会话
        User user = (User) session.getAttributes().get("user");
        Long pictureId = (Long) session.getAttributes().get("pictureId");
        // 当没有用户会话，需要初始化一个集合，所以使用`putIfAbsent`方法
        pictureSessions.putIfAbsent(pictureId, ConcurrentHashMap.newKeySet());
        pictureSessions.get(pictureId).add(session);

        // 2. 构造响应消息
        PictureEditResponseMessage pictureEditResponseMessage = new PictureEditResponseMessage();
        pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.INFO.getValue());
        String message = String.format("用户 %s 进入图片 %d 的编辑状态", user.getUserName(), pictureId);
        pictureEditResponseMessage.setMessage(message);
        pictureEditResponseMessage.setUser(userService.getUserVO(user));

        // 3. 广播消息
        broadcastToPicture(pictureId, pictureEditResponseMessage);
    }

    /**
     * 接收到客户端消息时调用，根据消息类别处理消息
     *
     * @param session WebSocketSession
     * @param message TextMessage
     * @throws Exception 抛出异常
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        // 1. 解析消息
        // 前端传过来的就是JSON字符串，所以直接将 JSON 字符串转换为 PictureEditRequestMessage 对象即可，不需要再进行一次 JSON 序列化了
        PictureEditRequestMessage editRequestMessage = JSONUtil.toBean(message.getPayload(), PictureEditRequestMessage.class);
        // 2. 获取消息类型
        String type = editRequestMessage.getType();
        PictureEditMessageTypeEnum editMessageTypeEnum = PictureEditMessageTypeEnum.getEnumByValue(type);
        // 3. 获取公共参数
        // 从 Session 属性中获取公共参数
        Map<String, Object> attributes = session.getAttributes();
        User user = (User) attributes.get("user");
        Long pictureId = (Long) attributes.get("pictureId");

        // 4. 通过 Disruptor 模式处理消息，避免线程阻塞
        // 将消息发布到 Disruptor 中，由消费者异步处理，避免在 WebSocket 线程中进行耗时操作，造成线程阻塞
        pictureEditEventProducer.publishEvent(editRequestMessage, session, user, pictureId);

//        // 4. 根据消息类型处理消息
//        // Java 14+ 引入的现代化语法，使用 switch 表达式来处理不同的消息类型，代码更简洁清晰
//        switch (editMessageTypeEnum) {
//            case ENTER_EDIT -> handleEnterEditMessage(editRequestMessage, session, user, pictureId);
//            case EDIT_ACTION -> handleEditActionMessage(editRequestMessage, session, user, pictureId);
//            case EXIT_EDIT -> handleExitEditMessage(editRequestMessage, session, user, pictureId);
//            default -> {
//                PictureEditResponseMessage responseMessage = new PictureEditResponseMessage();
//                responseMessage.setType(PictureEditMessageTypeEnum.ERROR.getValue());
//                responseMessage.setUser(userService.getUserVO(user));
//                responseMessage.setMessage("未知的消息类型: " + type);
//                session.sendMessage(new TextMessage(getMessageJson(responseMessage)));
//            }
//        }
    }

    /**
     * 进入编辑时调用
     *
     * @param editRequestMessage 编辑请求消息
     * @param session            会话
     * @param user               User
     * @param pictureId          图片 ID
     */
    public void handleEnterEditMessage(PictureEditRequestMessage editRequestMessage, WebSocketSession session, User user, Long pictureId) throws Exception {
        // 1. 没有正在编辑的的用户，才允许进入编辑
        if (!pictureEditingUsers.containsKey(pictureId)) {

            // 2. 添加正在编辑的用户
            pictureEditingUsers.put(pictureId, user.getId());

            // 3. 构造响应消息
            PictureEditResponseMessage pictureEditResponseMessage = new PictureEditResponseMessage();
            pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.ENTER_EDIT.getValue());
            String message = String.format("用户 %s 开始编辑图片 %d", user.getUserName(), pictureId);
            pictureEditResponseMessage.setMessage(message);
            pictureEditResponseMessage.setUser(userService.getUserVO(user));

            // 4. 广播消息
            broadcastToPicture(pictureId, pictureEditResponseMessage);
        }
    }

    /**
     * 编辑动作时调用
     *
     * @param editRequestMessage 编辑请求消息
     * @param session            会话
     * @param user               User
     * @param pictureId          图片 ID
     */
    public void handleEditActionMessage(PictureEditRequestMessage editRequestMessage, WebSocketSession session, User user, Long pictureId) throws Exception {
        // 1. 获取参数
        Long editingUserId = pictureEditingUsers.get(pictureId);
        String editAction = editRequestMessage.getEditAction();
        PictureEditActionEnum actionEnum = PictureEditActionEnum.getEnumByValue(editAction);
        if (actionEnum == null) {
            return;
        }
        // 2. 确认是当前编辑者
        if (editingUserId != null && editingUserId.equals(user.getId())) {

            // 3. 构造响应消息，发送编辑动作的消息通知
            PictureEditResponseMessage pictureEditResponseMessage = new PictureEditResponseMessage();
            pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.EDIT_ACTION.getValue());
            String message = String.format("用户 %s 正在执行 %s", user.getUserName(), actionEnum.getText());
            pictureEditResponseMessage.setMessage(message);
            pictureEditResponseMessage.setEditAction(editAction);
            pictureEditResponseMessage.setUser(userService.getUserVO(user));

            // 4. 广播消息
            // 广播给除了当前客户端之外的其他用户，否则会造成重复编辑
            broadcastToPicture(pictureId, pictureEditResponseMessage, session);
        }
    }

    /**
     * 退出编辑时调用
     *
     * @param editRequestMessage 编辑请求消息
     * @param session            会话
     * @param user               User
     * @param pictureId          图片 ID
     */
    public void handleExitEditMessage(PictureEditRequestMessage editRequestMessage, WebSocketSession session, User user, Long pictureId) throws Exception {
        Long editingUserId = pictureEditingUsers.get(pictureId);
        if (editingUserId != null && editingUserId.equals(user.getId())) {
            // 移除当前用户的编辑状态
            pictureEditingUsers.remove(pictureId);
            // 构造响应，发送退出编辑的消息通知
            PictureEditResponseMessage pictureEditResponseMessage = new PictureEditResponseMessage();
            pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.EXIT_EDIT.getValue());
            String message = String.format("%s退出编辑图片", user.getUserName());
            pictureEditResponseMessage.setMessage(message);
            pictureEditResponseMessage.setUser(userService.getUserVO(user));

            // 广播
            broadcastToPicture(pictureId, pictureEditResponseMessage);
        }
    }


    /**
     * 连接关闭时调用，释放资源，发送消息给所有会话，通知用户退出编辑状态
     *
     * @param session WebSocketSession
     * @param status  CloseStatus
     * @throws Exception 抛出异常
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        Map<String, Object> attributes = session.getAttributes();
        Long pictureId = (Long) attributes.get("pictureId");
        User user = (User) attributes.get("user");
        // 移除当前用户的编辑状态
        handleExitEditMessage(null, session, user, pictureId);

        Set<WebSocketSession> webSocketSessions = pictureSessions.get(pictureId);
        // 释放资源
        if (webSocketSessions != null) {
            webSocketSessions.remove(session);
            if (webSocketSessions.isEmpty()) {
                pictureSessions.remove(pictureId);
            }
        }
        // 构造消息
        // 响应
        PictureEditResponseMessage pictureEditResponseMessage = new PictureEditResponseMessage();
        pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.INFO.getValue());
        String message = String.format("用户 %s 退出图片 %d 的编辑", user.getUserName(), pictureId);
        pictureEditResponseMessage.setMessage(message);
        pictureEditResponseMessage.setUser(userService.getUserVO(user));

        // 广播
        broadcastToPicture(pictureId, pictureEditResponseMessage);
    }


    /**
     * 接下来很多消息都需要传递给所有协作者，所以先编写一个 **广播消息** 的方法。
     * 该方法会根据 pictureId，将响应消息发送给编辑该图片的所有会话
     * 考虑到可能会有消息不需要发送给编辑者本人的情况，
     * 该方法还可以接受 excludeSession 参数，支持排除掉向某个会话发送消息
     *
     * @param pictureId                  图片 ID
     * @param pictureEditResponseMessage 响应消息
     * @param excludeSession             需要被排除的会话
     */
    // 这里排除会话的原因是：当正在编辑的人，不需要发送给编辑者本人，所以排除掉编辑者本人的会话即可
    private void broadcastToPicture(Long pictureId,
                                    PictureEditResponseMessage pictureEditResponseMessage,
                                    WebSocketSession excludeSession)
            throws Exception {
        // 1. 获取该图片的所有WebSocket会话
        Set<WebSocketSession> sessions = pictureSessions.get(pictureId);
        if (CollUtil.isNotEmpty(sessions)) {
            // 2. 由于 PictureEditResponseMessage 中含有 UserVO 对象，包含id（Long）
            // 前端 JS 的长整数可能会丢失精度，所以使用 Jackson 自定义序列化器
            // 3. 获取 JSON 字符串
            String messageJson = getMessageJson(pictureEditResponseMessage);
            TextMessage textMessage = new TextMessage(messageJson);

            // 4. 遍历所有会话，广播发送消息
            for (WebSocketSession session : sessions) {
                // 排除掉的 session 不发送
                if (excludeSession != null && excludeSession.equals(session)) {
                    continue;
                }
                if (session.isOpen()) {
                    session.sendMessage(textMessage);
                }
            }
        }
    }

    /**
     * 重载广播方法，默认不排除任何会话
     *
     * @param pictureId                  图片 ID
     * @param pictureEditResponseMessage 响应消息
     * @throws Exception 抛出异常
     */
    // 默认不排除任何会话，进入和退出编辑的会话都需要发送消息，本人也可以收到消息，所以不排除任何会话即可
    private void broadcastToPicture(Long pictureId, PictureEditResponseMessage pictureEditResponseMessage) throws Exception {
        broadcastToPicture(pictureId, pictureEditResponseMessage, null);
    }

    /**
     * 获取 ObjectMapper 对象， 用于将对象转换为 JSON 字符串，并且配置 Long 类型转换为 String 类型，避免前端 JS 长整数丢失精度的问题
     *
     * @return ObjectMapper 对象
     */
    public static String getMessageJson(PictureEditResponseMessage pictureEditResponseMessage) throws JsonProcessingException {
        // 在将对象转换为 JSON 字符串时，将 Long 类型转换为 String 类型 （参考config.JacksonConfig.java）
        ObjectMapper objectMapper = new ObjectMapper();
        // 配置序列化
        SimpleModule simpleModule = new SimpleModule();
        simpleModule.addSerializer(Long.class, ToStringSerializer.instance);
        simpleModule.addSerializer(Long.TYPE, ToStringSerializer.instance);
        objectMapper.registerModule(simpleModule);

        // 3. 序列化为JSON字符串
        return objectMapper.writeValueAsString(pictureEditResponseMessage);
    }

}