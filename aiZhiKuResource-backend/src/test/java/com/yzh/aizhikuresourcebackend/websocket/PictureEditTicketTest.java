package com.yzh.aizhikuresourcebackend.websocket;

import com.yzh.aizhikuresourcebackend.config.auth.JwtInterceptor;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.controller.PictureController;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.exception.GlobalExceptionHandler;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.SpaceUserAuthManager;
import com.yzh.aizhikuresourcebackend.manager.websocket.PictureEditTicketService;
import com.yzh.aizhikuresourcebackend.manager.websocket.interceptor.WsHandshakeInterceptor;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.socket.WebSocketHandler;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 协同编辑一次性票据签发与 WebSocket 握手校验单元测试
 */
class PictureEditTicketTest {

    private final UserService userService = mock(UserService.class);
    private final PictureService pictureService = mock(PictureService.class);
    private final SpaceService spaceService = mock(SpaceService.class);
    private final SpaceUserAuthManager authManager = mock(SpaceUserAuthManager.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private PictureEditTicketService ticketService;
    private WsHandshakeInterceptor handshake;

    private final User user = new User();
    private final Picture picture = new Picture();
    private final Space space = new Space();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ticketService = new PictureEditTicketService();
        ReflectionTestUtils.setField(ticketService, "stringRedisTemplate", redis);
        ReflectionTestUtils.setField(ticketService, "pictureService", pictureService);
        ReflectionTestUtils.setField(ticketService, "spaceService", spaceService);
        ReflectionTestUtils.setField(ticketService, "spaceUserAuthManager", authManager);
        ReflectionTestUtils.setField(ticketService, "userService", userService);

        handshake = new WsHandshakeInterceptor();
        ReflectionTestUtils.setField(handshake, "pictureEditTicketService", ticketService);
        ReflectionTestUtils.setField(handshake, "userService", userService);

        user.setId(10L);
        user.setUserRole(UserEnums.USER.getValue());
        picture.setId(42L);
        picture.setSpaceId(8L);
        space.setId(8L);
        space.setSpaceType(1);
        when(userService.getById(10L)).thenReturn(user);
        when(pictureService.getById(42L)).thenReturn(picture);
        when(spaceService.getById(8L)).thenReturn(space);

        PictureController controller = new PictureController();
        ReflectionTestUtils.setField(controller, "pictureEditTicketService", ticketService);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        UserContext.set(10L, "user");
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void ticketEndpointRequiresJwt() throws Exception {
        UserContext.clear();
        MockMvcBuilders.standaloneSetup(new PictureController())
                .addInterceptors(new JwtInterceptor())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build()
                .perform(post("/picture/42/edit-ticket"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40100));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "viewer")
    void outsiderAndViewerCannotRequestTicket(String role) throws Exception {
        when(authManager.getPermissionList(space, user))
                .thenReturn(SpaceUserAuthManager.permissionsForRole(role));

        mvc.perform(post("/picture/42/edit-ticket"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40101))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = 0)
    void personalAndPublicPicturesCannotRequestTicket(Integer spaceType) throws Exception {
        if (spaceType == null) {
            picture.setSpaceId(null);
        } else {
            space.setSpaceType(spaceType);
        }
        when(authManager.getPermissionList(space, user))
                .thenReturn(SpaceUserAuthManager.permissionsForRole("admin"));

        mvc.perform(post("/picture/42/edit-ticket"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40101))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void issuedTicketBindsOneHandshakeToTheUserAndPicture() throws Exception {
        when(authManager.getPermissionList(space, user))
                .thenReturn(SpaceUserAuthManager.permissionsForRole("editor"));
        stubTicketStorage();

        String json = mvc.perform(post("/picture/42/edit-ticket"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString();
        String ticket = com.jayway.jsonpath.JsonPath.read(json, "$.data");
        assertTrue(ticket.matches("[A-Za-z0-9_-]{43}"));

        // 模拟 WebSocket 升级发生在无 JWT 上下文的独立请求。
        UserContext.clear();
        Map<String, Object> attributes = new HashMap<>();
        assertTrue(attemptHandshake(ticket, new MockHttpServletResponse(), attributes));
        assertEquals(Map.of("user", user, "userId", 10L, "pictureId", 42L), attributes);

        // 同一票据第二次握手应被拒绝（一次性原子消费防重放）
        MockHttpServletResponse replay = new MockHttpServletResponse();
        Map<String, Object> replayAttributes = new HashMap<>();
        assertFalse(attemptHandshake(ticket, replay, replayAttributes));
        assertEquals(401, replay.getStatus());
        assertTrue(replayAttributes.isEmpty());
    }

    @Test
    void bannedUserCannotRequestTicketOrUpgrade() throws Exception {
        // 场景一：已被封禁的用户直接申请票据 → 拒签
        user.setUserRole(UserEnums.BAN.getValue());
        mvc.perform(post("/picture/42/edit-ticket"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40100));

        // 场景二：签票时正常，握手前 30s 窗口内被封禁 → 握手阶段仍拦截 401
        user.setUserRole(UserEnums.USER.getValue());
        when(authManager.getPermissionList(space, user))
                .thenReturn(SpaceUserAuthManager.permissionsForRole("editor"));
        stubTicketStorage();
        String json = mvc.perform(post("/picture/42/edit-ticket"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String ticket = com.jayway.jsonpath.JsonPath.read(json, "$.data");

        user.setUserRole(UserEnums.BAN.getValue());
        MockHttpServletResponse response = new MockHttpServletResponse();
        Map<String, Object> attributes = new HashMap<>();
        assertFalse(attemptHandshake(ticket, response, attributes));
        assertEquals(401, response.getStatus());
        assertTrue(attributes.isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"invalid", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
    void missingMalformedAndExpiredTicketsCannotUpgrade(String ticket) {
        MockHttpServletResponse response = new MockHttpServletResponse();
        Map<String, Object> attributes = new HashMap<>();
        assertFalse(attemptHandshake(ticket, response, attributes));
        assertEquals(401, response.getStatus());
        assertTrue(attributes.isEmpty());
    }

    @Test
    void unavailableTicketStorageCannotUpgrade() {
        when(redis.execute(any(), anyList())).thenThrow(new RedisConnectionFailureException("offline"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        Map<String, Object> attributes = new HashMap<>();
        assertFalse(attemptHandshake("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", response, attributes));
        assertEquals(503, response.getStatus());
        assertTrue(attributes.isEmpty());
    }

    private boolean attemptHandshake(String ticket, MockHttpServletResponse response, Map<String, Object> attributes) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/ws/picture/edit");
        if (ticket != null) {
            request.setParameter("ticket", ticket);
        }
        // 房间由签发票据绑定，握手请求的资源参数无法覆盖。
        request.setParameter("pictureId", "99");
        return handshake.beforeHandshake(new ServletServerHttpRequest(request), new ServletServerHttpResponse(response),
                mock(WebSocketHandler.class), attributes);
    }

    @SuppressWarnings("unchecked")
    private void stubTicketStorage() {
        Map<String, String> tickets = new ConcurrentHashMap<>();
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), anyString(), eq(Duration.ofSeconds(30))))
                .thenAnswer(call -> tickets.putIfAbsent(call.getArgument(0), call.getArgument(1)) == null);
        when(redis.execute(any(), anyList())).thenAnswer(call -> {
            List<String> keys = call.getArgument(1);
            return tickets.remove(keys.get(0));
        });
    }
}
