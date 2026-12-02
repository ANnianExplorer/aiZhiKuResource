package com.yzh.aizhikuresourcebackend.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzh.aizhikuresourcebackend.config.JsonConfig;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.manager.websocket.PictureEditHandler;
import com.yzh.aizhikuresourcebackend.manager.websocket.enums.PictureEditActionEnum;
import com.yzh.aizhikuresourcebackend.manager.websocket.enums.PictureEditMessageTypeEnum;
import com.yzh.aizhikuresourcebackend.manager.websocket.model.PictureEditRequestMessage;
import com.yzh.aizhikuresourcebackend.manager.websocket.model.PictureEditResponseMessage;
import com.yzh.aizhikuresourcebackend.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * PictureEditHandler 序列化复用、后进协作者状态同步与广播异常隔离单元测试
 */
class PictureEditHandlerTest {

    private UserService userService;
    private PictureEditHandler handler;
    private User editor;
    private User viewer;

    @BeforeEach
    void setUp() {
        userService = mock(UserService.class);
        // 复用 JsonConfig 创建全局 ObjectMapper，验证真实 Long -> String 序列化配置
        ObjectMapper globalMapper = new JsonConfig().jacksonObjectMapper(Jackson2ObjectMapperBuilder.json());

        handler = new PictureEditHandler();
        ReflectionTestUtils.setField(handler, "userService", userService);
        ReflectionTestUtils.setField(handler, "objectMapper", globalMapper);

        editor = new User();
        editor.setId(1918234567890123456L);
        editor.setUserName("Alice");
        UserVO editorVo = new UserVO();
        editorVo.setId(editor.getId());
        editorVo.setUserName(editor.getUserName());

        viewer = new User();
        viewer.setId(1918234567890123999L);
        viewer.setUserName("Bob");
        UserVO viewerVo = new UserVO();
        viewerVo.setId(viewer.getId());
        viewerVo.setUserName(viewer.getUserName());

        when(userService.getById(editor.getId())).thenReturn(editor);
        when(userService.getById(viewer.getId())).thenReturn(viewer);
        when(userService.getUserVO(editor)).thenReturn(editorVo);
        when(userService.getUserVO(viewer)).thenReturn(viewerVo);
    }

    @Test
    void getMessageJsonSerializesSnowflakeLongAsString() throws Exception {
        PictureEditResponseMessage msg = new PictureEditResponseMessage();
        msg.setType(PictureEditMessageTypeEnum.ENTER_EDIT.getValue());
        msg.setUser(userService.getUserVO(editor));

        String json = handler.getMessageJson(msg);
        assertTrue(json.contains("\"id\":\"1918234567890123456\""), "雪花 ID 必须序列化为字符串防前端丢精度: " + json);
    }

    @Test
    void lateJoinerReceivesCurrentEditingUserSync() throws Exception {
        Long pictureId = 100L;
        WebSocketSession editorSession = mockSession("s-editor", editor, pictureId);
        WebSocketSession viewerSession = mockSession("s-viewer", viewer, pictureId);

        // 1. Alice 建连并抢占编辑权
        handler.afterConnectionEstablished(editorSession);
        handler.handleEnterEditMessage(new PictureEditRequestMessage(), editorSession, editor, pictureId);

        // 2. Bob 后进入房间，应立即收到单播 ENTER_EDIT 同步 Alice 的编辑态，以及 INFO 进入通知
        handler.afterConnectionEstablished(viewerSession);

        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(viewerSession, times(2)).sendMessage(captor.capture());
        List<String> payloads = captor.getAllValues().stream().map(TextMessage::getPayload).toList();
        assertTrue(payloads.get(0).contains("\"type\":\"ENTER_EDIT\"")
                && payloads.get(0).contains("\"id\":\"1918234567890123456\""));
        assertTrue(payloads.get(1).contains("\"type\":\"INFO\""));
    }

    @Test
    void brokenSessionDuringBroadcastDoesNotBlockHealthyCollaborators() throws Exception {
        Long pictureId = 200L;
        WebSocketSession editorSession = mockSession("s-editor", editor, pictureId);
        WebSocketSession brokenSession = mockSession("s-broken", viewer, pictureId);
        WebSocketSession healthySession = mockSession("s-healthy", viewer, pictureId);

        handler.afterConnectionEstablished(editorSession);
        handler.afterConnectionEstablished(brokenSession);
        handler.afterConnectionEstablished(healthySession);
        handler.handleEnterEditMessage(new PictureEditRequestMessage(), editorSession, editor, pictureId);

        // 模拟其中一个观看者连接发送异常
        doThrow(new IOException("broken pipe")).when(brokenSession).sendMessage(any(TextMessage.class));

        PictureEditRequestMessage actionMsg = new PictureEditRequestMessage();
        actionMsg.setType(PictureEditMessageTypeEnum.EDIT_ACTION.getValue());
        actionMsg.setEditAction(PictureEditActionEnum.ROTATE_LEFT.getValue());
        handler.handleEditActionMessage(actionMsg, editorSession, editor, pictureId);

        // 健康观看者仍能收到 ROTATE_LEFT，编辑者本人不会收到回环动作
        ArgumentCaptor<TextMessage> healthyCaptor = ArgumentCaptor.forClass(TextMessage.class);
        verify(healthySession, atLeastOnce()).sendMessage(healthyCaptor.capture());
        assertTrue(healthyCaptor.getAllValues().stream()
                .map(TextMessage::getPayload)
                .anyMatch(p -> p.contains("\"editAction\":\"ROTATE_LEFT\"")));

        ArgumentCaptor<TextMessage> editorCaptor = ArgumentCaptor.forClass(TextMessage.class);
        verify(editorSession, atLeastOnce()).sendMessage(editorCaptor.capture());
        assertTrue(editorCaptor.getAllValues().stream()
                .map(TextMessage::getPayload)
                .noneMatch(p -> p.contains("\"editAction\":\"ROTATE_LEFT\"")));

        // 确认非当前编辑者发起抢占会被原子拦截（不会额外广播 ENTER_EDIT）
        handler.handleEnterEditMessage(new PictureEditRequestMessage(), healthySession, viewer, pictureId);
        verify(editorSession, never()).sendMessage(any(org.springframework.web.socket.BinaryMessage.class));
    }

    private WebSocketSession mockSession(String id, User user, Long pictureId) {
        WebSocketSession session = mock(WebSocketSession.class);
        Map<String, Object> attrs = new HashMap<>();
        attrs.put("user", user);
        attrs.put("userId", user.getId());
        attrs.put("pictureId", pictureId);
        when(session.getId()).thenReturn(id);
        when(session.getAttributes()).thenReturn(attrs);
        when(session.isOpen()).thenReturn(true);
        return session;
    }
}
