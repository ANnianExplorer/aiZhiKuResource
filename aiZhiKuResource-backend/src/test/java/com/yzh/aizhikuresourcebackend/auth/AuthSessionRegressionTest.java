package com.yzh.aizhikuresourcebackend.auth;

import com.yzh.aizhikuresourcebackend.controller.WechatController;
import com.yzh.aizhikuresourcebackend.domain.dto.login.PasswordLoginRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.manager.login.PasswordLoginStrategy;
import com.yzh.aizhikuresourcebackend.service.CaptchaService;
import com.yzh.aizhikuresourcebackend.service.impl.LoginServiceImpl;
import io.jsonwebtoken.Jwts;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.WxMpUseService;
import com.yzh.aizhikuresourcebackend.utils.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthSessionRegressionTest {
    @Test
    void pendingPasswordAccountCannotAuthenticateWithLegacyPassword() {
        UserService users = mock(UserService.class);
        PasswordLoginStrategy strategy = new PasswordLoginStrategy();
        ReflectionTestUtils.setField(strategy, "userService", users);
        ReflectionTestUtils.setField(strategy, "captchaService", mock(CaptchaService.class));
        User user = new User();
        user.setNeedResetPassword(1);
        when(users.getOne(any())).thenReturn(user);
        PasswordLoginRequest request = new PasswordLoginRequest();
        request.setUserAccount("third-party");
        request.setUserPassword("legacy");
        BusinessException error = assertThrows(BusinessException.class, () -> strategy.execute(request));
        assertTrue(error.getMessage().contains("已绑定"));
    }

    @Test
    void staleRefreshCannotMintTokensAtTheNewAccountVersion() {
        var jwt = mock(JwtUtils.class);
        var users = mock(UserService.class);
        var login = new LoginServiceImpl();
        ReflectionTestUtils.setField(login, "jwtUtils", jwt);
        ReflectionTestUtils.setField(login, "userService", users);
        when(jwt.consumeRefreshToken("old")).thenReturn(
                Jwts.claims().subject("7").add("tokenVersion", 1).build());
        User user = new User();
        user.setIsDelete(0);
        user.setTokenVersion(2);
        when(users.getById(7L)).thenReturn(user);
        assertThrows(BusinessException.class, () -> login.refreshToken("old"));
        verify(jwt, never()).generateRefreshToken(anyLong(), anyInt(), anyString(), anyBoolean());
    }

    @Test
    void accessChecksCurrentAuthorityEvenAfterEarlierSuccessfulRequest() {
        JwtUtils jwt = new JwtUtils();
        UserService users = mock(UserService.class);
        ReflectionTestUtils.setField(jwt, "secret", UUID.randomUUID().toString());
        ReflectionTestUtils.setField(jwt, "accessTokenExpireMinutes", 15L);
        ReflectionTestUtils.setField(jwt, "userService", users);
        User user = new User();
        user.setUserRole("admin");
        user.setTokenVersion(1);
        when(users.getById(7L)).thenReturn(user);
        String access = jwt.generateAccessToken(7L, "admin", 1, "mobile", false, false);
        assertEquals("7", jwt.parseAccessToken(access).getSubject());
        user.setUserRole("user");
        assertThrows(BusinessException.class, () -> jwt.parseAccessToken(access));
        user.setUserRole("admin");
        user.setTokenVersion(2);
        assertThrows(BusinessException.class, () -> jwt.parseAccessToken(access));
        user.setTokenVersion(1);
        user.setNeedResetPassword(1);
        assertThrows(BusinessException.class, () -> jwt.parseAccessToken(access));
        String fresh = jwt.generateAccessToken(7L, "admin", 1, "mobile", true, true);
        assertEquals(true, jwt.parseAccessToken(fresh).get("freshCredentialLogin"));
    }

    @Test
    void qrLoginReturnsAccessInBodyAndRefreshOnlyInCookie() {
        WxMpUseService wx = mock(WxMpUseService.class);
        WechatController controller = new WechatController();
        ReflectionTestUtils.setField(controller, "wechatMpService", wx);
        when(wx.checkLoginStatus("scene")).thenReturn(Map.of(
                "status", "done", "accessToken", "access", "refreshToken", "refresh"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        var body = controller.checkLoginStatus("scene", response).getData();
        assertFalse(body.containsKey("refreshToken"));
        assertEquals("access", body.get("accessToken"));
        assertEquals(1, response.getCookies().length);
        var cookie = response.getCookies()[0];
        assertEquals("refresh", cookie.getValue());
        assertTrue(cookie.isHttpOnly());
        assertEquals("/api/user/refresh-token", cookie.getPath());
        when(wx.checkLoginStatus("pending")).thenReturn(Map.of("status", "waiting"));
        MockHttpServletResponse pending = new MockHttpServletResponse();
        controller.checkLoginStatus("pending", pending);
        assertEquals(0, pending.getCookies().length);
    }
}
