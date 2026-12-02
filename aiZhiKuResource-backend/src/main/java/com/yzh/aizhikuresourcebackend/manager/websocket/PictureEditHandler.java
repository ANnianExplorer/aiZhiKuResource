package com.yzh.aizhikuresourcebackend.manager.websocket;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.manager.websocket.disruptor.PictureEditEventProducer;
import com.yzh.aizhikuresourcebackend.manager.websocket.enums.PictureEditActionEnum;
import com.yzh.aizhikuresourcebackend.manager.websocket.enums.PictureEditMessageTypeEnum;
import com.yzh.aizhikuresourcebackend.manager.websocket.model.PictureEditRequestMessage;
import com.yzh.aizhikuresourcebackend.manager.websocket.model.PictureEditResponseMessage;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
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
 * 图片协同编辑 WebSocket 处理器
 * <p>
 * 按 pictureId 维护房间内的在线会话集合与唯一当前编辑者，接收文本消息后投递至 Disruptor 异步分发，
 * 将进入编辑、旋转/缩放动作、退出编辑等消息实时广播给同图协作者。
 *
 * @author yzh
 * @since 2026/5/9
 */
@Component
@Slf4j
public class PictureEditHandler extends TextWebSocketHandler {

    @Resource
    private UserService userService;

    /**
     * 复用 JsonConfig 中注册的全局 ObjectMapper Bean（已统一配置 Long -> String 序列化，避免前端 JS 精度丢失且线程安全）
     */
    @Resource
    private ObjectMapper objectMapper;

    @Resource
    @Lazy
    private PictureEditEventProducer pictureEditEventProducer;

    /**
     * 每张图片的当前编辑者，key: pictureId, value: 当前持有编辑权的用户 ID
     */
    private final Map<Long, Long> pictureEditingUsers = new ConcurrentHashMap<>();

    /**
     * 每张图片的在线协作会话集合，key: pictureId, value: 线程安全的 WebSocketSession 集合
     */
    private final Map<Long, Set<WebSocketSession>> pictureSessions = new ConcurrentHashMap<>();

    /**
     * 连接建立成功时调用：登记房间会话、向全员广播进入通知，并向当前新连接同步已有编辑者状态
     *
     * @param session WebSocketSession
     * @throws Exception 抛出异常
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        // 1. 取出握手阶段通过票据绑定的用户信息与图片 ID
        User user = (User) session.getAttributes().get("user");
        Long pictureId = (Long) session.getAttributes().get("pictureId");
        if (user == null || pictureId == null) {
            return;
        }
        // 2. 原子登记房间会话，避免与空房间清理竞态
        pictureSessions.compute(pictureId, (key, sessions) -> {
            Set<WebSocketSession> target = sessions != null ? sessions : ConcurrentHashMap.newKeySet();
            target.add(session);
            return target;
        });

        // 3. 若当前图片已有其他协作者正在编辑，单播同步 ENTER_EDIT 状态给新进入者（避免后进协作者误以为无人编辑）
        Long editingUserId = pictureEditingUsers.get(pictureId);
        if (editingUserId != null) {
            User editingUser = userService.getById(editingUserId);
            if (editingUser != null) {
                PictureEditResponseMessage syncMessage = new PictureEditResponseMessage();
                syncMessage.setType(PictureEditMessageTypeEnum.ENTER_EDIT.getValue());
                syncMessage.setMessage(String.format("用户 %s 正在编辑图片 %d", editingUser.getUserName(), pictureId));
                syncMessage.setUser(userService.getUserVO(editingUser));
                sendToSession(session, syncMessage);
            }
        }

        // 4. 构造并广播进入协作房间通知
        PictureEditResponseMessage pictureEditResponseMessage = new PictureEditResponseMessage();
        pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.INFO.getValue());
        String message = String.format("用户 %s 进入图片 %d 的编辑状态", user.getUserName(), pictureId);
        pictureEditResponseMessage.setMessage(message);
        pictureEditResponseMessage.setUser(userService.getUserVO(user));
        broadcastToPicture(pictureId, pictureEditResponseMessage);
    }

    /**
     * 接收到客户端文本消息时调用：反序列化后投递到 Disruptor 无锁队列异步处理，避免阻塞 WebSocket I/O 线程
     *
     * @param session WebSocketSession
     * @param message TextMessage
     * @throws Exception 抛出异常
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        // 1. 解析客户端 JSON 消息体
        PictureEditRequestMessage editRequestMessage = JSONUtil.toBean(message.getPayload(), PictureEditRequestMessage.class);
        // 2. 从握手阶段绑定的会话属性中获取当前用户与图片 ID
        Map<String, Object> attributes = session.getAttributes();
        User user = (User) attributes.get("user");
        Long pictureId = (Long) attributes.get("pictureId");
        if (user == null || pictureId == null) {
            return;
        }
        // 3. 发布事件到 Disruptor，由消费线程异步分发处理与广播
        pictureEditEventProducer.publishEvent(editRequestMessage, session, user, pictureId);
    }

    /**
     * 进入编辑状态：原子抢占图片编辑权，抢占成功后广播给房间所有协作者
     *
     * @param editRequestMessage 编辑请求消息
     * @param session            会话
     * @param user               操作用户
     * @param pictureId          图片 ID
     */
    public void handleEnterEditMessage(PictureEditRequestMessage editRequestMessage, WebSocketSession session, User user, Long pictureId) throws Exception {
        // 1. 原子抢占编辑权（putIfAbsent 替代 containsKey + put，防止多消费者扩展时的竞态）
        if (pictureEditingUsers.putIfAbsent(pictureId, user.getId()) == null) {
            // 2. 构造进入编辑响应消息
            PictureEditResponseMessage pictureEditResponseMessage = new PictureEditResponseMessage();
            pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.ENTER_EDIT.getValue());
            String message = String.format("用户 %s 开始编辑图片 %d", user.getUserName(), pictureId);
            pictureEditResponseMessage.setMessage(message);
            pictureEditResponseMessage.setUser(userService.getUserVO(user));

            // 3. 广播给房间内全部协作者（含本人，用于确认进入编辑态）
            broadcastToPicture(pictureId, pictureEditResponseMessage);
        }
    }

    /**
     * 执行编辑动作：仅当前编辑者允许操作，广播给房间内其他协作者（排除本人防重复渲染）
     *
     * @param editRequestMessage 编辑请求消息
     * @param session            会话
     * @param user               操作用户
     * @param pictureId          图片 ID
     */
    public void handleEditActionMessage(PictureEditRequestMessage editRequestMessage, WebSocketSession session, User user, Long pictureId) throws Exception {
        // 1. 校验动作枚举合法性
        Long editingUserId = pictureEditingUsers.get(pictureId);
        String editAction = editRequestMessage.getEditAction();
        PictureEditActionEnum actionEnum = PictureEditActionEnum.getEnumByValue(editAction);
        if (actionEnum == null) {
            return;
        }
        // 2. 仅允许当前持有编辑权的用户广播动作
        if (editingUserId != null && editingUserId.equals(user.getId())) {
            PictureEditResponseMessage pictureEditResponseMessage = new PictureEditResponseMessage();
            pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.EDIT_ACTION.getValue());
            String message = String.format("用户 %s 正在执行 %s", user.getUserName(), actionEnum.getText());
            pictureEditResponseMessage.setMessage(message);
            pictureEditResponseMessage.setEditAction(editAction);
            pictureEditResponseMessage.setUser(userService.getUserVO(user));

            // 3. 排除编辑者本人会话，避免本人前端重复执行同一旋转/缩放操作
            broadcastToPicture(pictureId, pictureEditResponseMessage, session);
        }
    }

    /**
     * 退出编辑状态：仅释放当前用户持有的编辑权并广播给房间全员
     *
     * @param editRequestMessage 编辑请求消息
     * @param session            会话
     * @param user               操作用户
     * @param pictureId          图片 ID
     */
    public void handleExitEditMessage(PictureEditRequestMessage editRequestMessage, WebSocketSession session, User user, Long pictureId) throws Exception {
        // 原子校验并移除当前用户的编辑权，防止并发下误删其他用户的编辑锁
        if (pictureEditingUsers.remove(pictureId, user.getId())) {
            PictureEditResponseMessage pictureEditResponseMessage = new PictureEditResponseMessage();
            pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.EXIT_EDIT.getValue());
            String message = String.format("%s退出编辑图片", user.getUserName());
            pictureEditResponseMessage.setMessage(message);
            pictureEditResponseMessage.setUser(userService.getUserVO(user));

            broadcastToPicture(pictureId, pictureEditResponseMessage);
        }
    }

    /**
     * 连接关闭时调用：自动释放编辑权、原子清理房间会话集合，并广播离开通知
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
        if (pictureId == null || user == null) {
            return;
        }
        // 1. 若断连者正持有编辑权，先释放编辑状态并广播 EXIT_EDIT
        handleExitEditMessage(null, session, user, pictureId);

        // 2. 原子摘除会话并在房间为空时清理 key，防止内存泄漏与建连竞态
        pictureSessions.computeIfPresent(pictureId, (key, sessions) -> {
            sessions.remove(session);
            return sessions.isEmpty() ? null : sessions;
        });

        // 3. 构造并广播离开房间通知
        PictureEditResponseMessage pictureEditResponseMessage = new PictureEditResponseMessage();
        pictureEditResponseMessage.setType(PictureEditMessageTypeEnum.INFO.getValue());
        String message = String.format("用户 %s 退出图片 %d 的编辑", user.getUserName(), pictureId);
        pictureEditResponseMessage.setMessage(message);
        pictureEditResponseMessage.setUser(userService.getUserVO(user));
        broadcastToPicture(pictureId, pictureEditResponseMessage);
    }

    /**
     * 向同一图片房间内的协作者广播响应消息（支持排除指定会话，且隔离单个连接发送异常）
     *
     * @param pictureId                  图片 ID
     * @param pictureEditResponseMessage 响应消息
     * @param excludeSession             需要排除的会话（可为 null）
     */
    private void broadcastToPicture(Long pictureId,
                                    PictureEditResponseMessage pictureEditResponseMessage,
                                    WebSocketSession excludeSession)
            throws Exception {
        Set<WebSocketSession> sessions = pictureSessions.get(pictureId);
        if (CollUtil.isEmpty(sessions)) {
            return;
        }
        String messageJson = getMessageJson(pictureEditResponseMessage);
        TextMessage textMessage = new TextMessage(messageJson);

        for (WebSocketSession session : sessions) {
            if (excludeSession != null && excludeSession.equals(session)) {
                continue;
            }
            sendTextSafely(session, textMessage, pictureId);
        }
    }

    /**
     * 重载广播方法，默认向房间内所有在线协作者广播
     *
     * @param pictureId                  图片 ID
     * @param pictureEditResponseMessage 响应消息
     */
    private void broadcastToPicture(Long pictureId, PictureEditResponseMessage pictureEditResponseMessage) throws Exception {
        broadcastToPicture(pictureId, pictureEditResponseMessage, null);
    }

    /**
     * 向单个会话发送响应消息
     *
     * @param session                    目标会话
     * @param pictureEditResponseMessage 响应消息
     */
    public void sendToSession(WebSocketSession session, PictureEditResponseMessage pictureEditResponseMessage) throws JsonProcessingException {
        if (session == null || !session.isOpen()) {
            return;
        }
        TextMessage textMessage = new TextMessage(getMessageJson(pictureEditResponseMessage));
        Long pictureId = (Long) session.getAttributes().get("pictureId");
        sendTextSafely(session, textMessage, pictureId);
    }

    /**
     * 安全发送文本帧：捕获单个异常断开连接引发的 IOException，避免中断同房间其他协作者的广播循环
     */
    private void sendTextSafely(WebSocketSession session, TextMessage textMessage, Long pictureId) {
        if (!session.isOpen()) {
            return;
        }
        try {
            session.sendMessage(textMessage);
        } catch (Exception e) {
            log.warn("协同编辑消息推送失败，已跳过该会话: pictureId={}, sessionId={}, err={}",
                    pictureId, session.getId(), e.getMessage());
        }
    }

    /**
     * 使用全局 ObjectMapper Bean 序列化协同编辑响应消息
     * <p>
     * 复用 JsonConfig 中已配置好的 ToStringSerializer（Long -> String），
     * 避免前端 JS 解析 19 位雪花 ID 丢失精度，同时消除反复创建或修改 ObjectMapper 的并发与内存隐患。
     *
     * @param pictureEditResponseMessage 响应消息对象
     * @return JSON 字符串
     */
    public String getMessageJson(PictureEditResponseMessage pictureEditResponseMessage) throws JsonProcessingException {
        return objectMapper.writeValueAsString(pictureEditResponseMessage);
    }
}
