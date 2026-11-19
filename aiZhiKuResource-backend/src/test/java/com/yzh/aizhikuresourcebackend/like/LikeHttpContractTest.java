package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.controller.ResourceInteractionController;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.LikeCommandRequest;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeStateVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.GlobalExceptionHandler;
import com.yzh.aizhikuresourcebackend.manager.like.LikeClientIpResolver;
import com.yzh.aizhikuresourcebackend.service.LikeCommandService;
import com.yzh.aizhikuresourcebackend.service.ResourceInteractionService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.like.LikeMqUnavailableException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 点赞三路入口的 HTTP 契约测试（standalone MockMvc，不启动 Spring 容器）。
 *
 * <p>只验证 controller 层的三件事：
 * <ol>
 *   <li>路径 → {@link LikeWriteMode} 的路由是否正确；</li>
 *   <li>HTTP 语义：MySQL/Redis 是 200 终态；MQ 成功受理是 202，
 *       发送结果未知是 200，Broker 不可用是 503；</li>
 *   <li>IP / User-Agent 是否原样透传给服务层（写关系审计字段要用）。</li>
 * </ol>
 *
 * <p>策略内部的占位异常（Redis/MQ 在 Stage 1 返回 50001）由
 * {@link LikeWriteStrategyTest} 覆盖，这里不重复测。
 *
 * <p>使用 standalone 的原因：完整上下文需要 MySQL、Redis、AI Key 等外部依赖，
 * 契约测试只依赖 controller 与异常处理器，保持毫秒级反馈。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikeHttpContractTest {

    /** 规范 UUID（带版本位与变体位），与线上客户端格式一致。 */
    private static final String REQUEST_ID = "b7805c07-ed68-4b1f-a2ca-e04652d0009f";

    private static final String USER_AGENT = "JUnit-Agent";

    /** 默认不信任转发头，MockMvc 的 remoteAddr 即客户端地址。 */
    private static final String CLIENT_IP = "127.0.0.1";

    private static final String REQUEST_BODY = """
            {"requestId":"%s","targetType":"picture","targetId":"20001",
             "liked":true,"expectedVersion":"0"}
            """.formatted(REQUEST_ID);

    private MockMvc mvc;

    private LikeCommandService likeCommandService;

    @Test
    void comparisonEndpointsAreUnavailableInProduction() throws Exception {
        assertComparisonEndpointsClosed(true, new MockEnvironment());
    }

    @Test
    void comparisonEndpointsRequireExplicitOptInInLoadtest() throws Exception {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("loadtest");
        assertComparisonEndpointsClosed(false, environment);
    }

    private void assertComparisonEndpointsClosed(boolean enabled, MockEnvironment environment) throws Exception {
        ResourceInteractionController controller = new ResourceInteractionController();
        LikeProperties properties = new LikeProperties();
        properties.setComparisonEndpointsEnabled(enabled);
        ReflectionTestUtils.setField(controller, "likeCommandService", likeCommandService);
        ReflectionTestUtils.setField(controller, "likeProperties", properties);
        ReflectionTestUtils.setField(controller, "clientIpResolver", ipResolver(properties));
        ReflectionTestUtils.setField(controller, "environment", environment);
        MockMvc closed = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        for (String mode : new String[]{"mysql", "redis", "mq"}) {
            closed.perform(post("/interaction/like/commands/" + mode)
                            .contentType(MediaType.APPLICATION_JSON).content(REQUEST_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(ErrorCode.NOT_FOUND_ERROR.getCode()))
                    .andExpect(jsonPath("$.data").isEmpty())
                    .andExpect(jsonPath("$.message").value("点赞对照入口未开放"));
        }
        verifyNoInteractions(likeCommandService);
    }

    @BeforeEach
    void setUp() {
        likeCommandService = mock(LikeCommandService.class);
        ResourceInteractionController controller = new ResourceInteractionController();
        LikeProperties properties = new LikeProperties();
        properties.setComparisonEndpointsEnabled(true);
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("loadtest");
        ReflectionTestUtils.setField(controller, "likeProperties", properties);
        ReflectionTestUtils.setField(controller, "clientIpResolver", ipResolver(properties));
        ReflectionTestUtils.setField(controller, "environment", environment);
        // controller 用 @Resource 字段注入，standalone 场景通过反射补齐依赖。
        ReflectionTestUtils.setField(controller, "likeCommandService", likeCommandService);
        ReflectionTestUtils.setField(controller, "resourceInteractionService",
                mock(ResourceInteractionService.class));
        ReflectionTestUtils.setField(controller, "userService", mock(UserService.class));
        mvc = MockMvcBuilders.standaloneSetup(controller)
                // 未登录时 UserContext 抛 BusinessException，需要 advice 转成统一响应体。
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        // 模拟 JwtInterceptor 已解析出登录用户；@AfterEach 必须清理，避免线程复用污染。
        UserContext.set(10L, "user");
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void defaultCommandRoutesToMysqlAndPassesAuditFields() throws Exception {
        when(likeCommandService.submit(eq(10L), any(LikeCommandRequest.class),
                eq(LikeWriteMode.MYSQL), eq(CLIENT_IP), eq(USER_AGENT)))
                .thenReturn(applied());

        mvc.perform(post("/interaction/like/commands")
                        .header("User-Agent", USER_AGENT)
                        .header("X-Forwarded-For", "192.0.2.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("APPLIED"))
                .andExpect(jsonPath("$.data.resultVersion").value("1"))
                .andExpect(jsonPath("$.data.resultLiked").value(true));

        // 默认入口必须显式落到 MySQL 模式，后续切换默认模式时这条断言会先报警。
        verify(likeCommandService).submit(eq(10L), any(LikeCommandRequest.class),
                eq(LikeWriteMode.MYSQL), eq(CLIENT_IP), eq(USER_AGENT));
    }

    @Test
    void mysqlEntryRoutesToMysql() throws Exception {
        when(likeCommandService.submit(eq(10L), any(LikeCommandRequest.class),
                eq(LikeWriteMode.MYSQL), eq(CLIENT_IP), eq(USER_AGENT)))
                .thenReturn(applied());

        mvc.perform(post("/interaction/like/commands/mysql")
                        .header("User-Agent", USER_AGENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPLIED"));

        verify(likeCommandService).submit(eq(10L), any(LikeCommandRequest.class),
                eq(LikeWriteMode.MYSQL), eq(CLIENT_IP), eq(USER_AGENT));
    }

    @Test
    void redisEntryRoutesToRedis() throws Exception {
        when(likeCommandService.submit(eq(10L), any(LikeCommandRequest.class),
                eq(LikeWriteMode.REDIS), eq(CLIENT_IP), eq(USER_AGENT)))
                .thenReturn(applied());

        mvc.perform(post("/interaction/like/commands/redis")
                        .header("User-Agent", USER_AGENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPLIED"));

        verify(likeCommandService).submit(eq(10L), any(LikeCommandRequest.class),
                eq(LikeWriteMode.REDIS), eq(CLIENT_IP), eq(USER_AGENT));
    }

    @Test
    void mqEntryReturns202Accepted() throws Exception {
        when(likeCommandService.submit(eq(10L), any(LikeCommandRequest.class),
                eq(LikeWriteMode.MQ), eq(CLIENT_IP), eq(USER_AGENT)))
                .thenReturn(new LikeCommandResultVO(REQUEST_ID,
                        LikeCommandStatusEnum.ACCEPTED, null, true, true));

        mvc.perform(post("/interaction/like/commands/mq")
                        .header("User-Agent", USER_AGENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                // 202 是异步语义：客户端必须再轮询回执拿终态，不能把 202 当成已生效。
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));

        verify(likeCommandService).submit(eq(10L), any(LikeCommandRequest.class),
                eq(LikeWriteMode.MQ), eq(CLIENT_IP), eq(USER_AGENT));
    }

    @Test
    void mqEntryReturns200ForUnknownSendResult() throws Exception {
        when(likeCommandService.submit(eq(10L), any(LikeCommandRequest.class),
                eq(LikeWriteMode.MQ), eq(CLIENT_IP), eq(USER_AGENT)))
                .thenReturn(new LikeCommandResultVO(REQUEST_ID,
                        LikeCommandStatusEnum.UNKNOWN, null, null, false));

        mvc.perform(post("/interaction/like/commands/mq")
                        .header("User-Agent", USER_AGENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                // 发送结果未知：消息可能已到达，HTTP 200 让客户端保留 requestId 轮询。
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNKNOWN"));
    }

    @Test
    void mqEntryReturns503WhenBrokerUnavailable() throws Exception {
        when(likeCommandService.submit(eq(10L), any(LikeCommandRequest.class),
                eq(LikeWriteMode.MQ), eq(CLIENT_IP), eq(USER_AGENT)))
                .thenThrow(new LikeMqUnavailableException("broker down"));

        mvc.perform(post("/interaction/like/commands/mq")
                        .header("User-Agent", USER_AGENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                // 入口不可用必须 503：不能返回 202 谎报受理，也不能返回 200 让脚本误判。
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(ErrorCode.OPERATION_ERROR.getCode()));
    }

    @Test
    void unknownReceiptReturnsUnknown() throws Exception {
        when(likeCommandService.findResult(10L, REQUEST_ID))
                .thenReturn(LikeCommandResultVO.pending(REQUEST_ID, LikeCommandStatusEnum.UNKNOWN));

        mvc.perform(get("/interaction/like/commands/{requestId}", REQUEST_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNKNOWN"));
    }

    @Test
    void stateReturnsRelationSnapshot() throws Exception {
        when(likeCommandService.findState(10L, "picture", "20001"))
                .thenReturn(new LikeStateVO(true, true, "3", "5"));

        mvc.perform(get("/interaction/like/state")
                        .param("targetType", "picture")
                        .param("targetId", "20001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.managed").value(true))
                .andExpect(jsonPath("$.data.liked").value(true))
                .andExpect(jsonPath("$.data.version").value("3"))
                .andExpect(jsonPath("$.data.likeCount").value("5"));
    }

    /**
     * 未登录：{@link UserContext#getUserId()} 抛 {@link com.yzh.aizhikuresourcebackend.exception.BusinessException}，
     * 经 {@link GlobalExceptionHandler} 转成 HTTP 200 + code=40100 的统一响应体。
     *
     * <p>注意断言的是 body.code 而不是 HTTP 状态码——项目约定业务异常一律 200，
     * 压测脚本同理必须断言 {@code $.code}。
     */
    @Test
    void notLoginReturns40100InBody() throws Exception {
        UserContext.clear();

        mvc.perform(post("/interaction/like/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.NOT_LOGIN_ERROR.getCode()));
    }

    /**
     * 构造 controller 的客户端地址解析依赖。
     *
     * @param properties 点赞配置
     * @return 解析器
     */
    private static LikeClientIpResolver ipResolver(LikeProperties properties) {
        LikeClientIpResolver resolver = new LikeClientIpResolver();
        ReflectionTestUtils.setField(resolver, "properties", properties);
        return resolver;
    }

    /**
     * 构造一条“已生效”的终态回执。
     *
     * @return 首次点赞的终态结果
     */
    private static LikeCommandResultVO applied() {
        return new LikeCommandResultVO(REQUEST_ID, LikeCommandStatusEnum.APPLIED,
                "1", true, true);
    }
}
