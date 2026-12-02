package com.yzh.aizhikuresourcebackend.config;

import com.yzh.aizhikuresourcebackend.config.auth.JwtInterceptor;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 拦截器配置
 * Jwt拦截器：验证JWT的有效性，解析JWT获取用户信息，并将用户信息存储在UserContext中，以便后续业务层使用。
 *
 * @author yzh
 * @since 2026/6/7
 **/
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Resource
    private JwtInterceptor jwtInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/**") // 拦截所有请求（context-path=/api 已在 server 层剥离，此处用 servlet 相对路径）
                .excludePathPatterns( // 排除以下不被拦截的接口（servlet 相对路径，不含 /api 前缀）
                        // Knife4j / OpenAPI 文档（开发环境使用，前端 openapi 生成工具需要访问）
                        "/v3/api-docs/**",
                        "/doc.html",
                        "/swagger-resources/**",
                        "/webjars/**",
                        // Actuator / Prometheus 抓取端点（开发期匿名；生产由网络/认证层保护）
                        "/actuator/**",
                        // 用户认证相关：无需登录
                        "/user/login",
                        "/user/login/**",
                        "/user/send-verify-code",
                        "/user/captcha",
                        "/user/refresh-token",  // 刷新 Token：不走 JWT 拦截，由业务自行验证 RT Cookie
                        "/user/register",
                        // 仅协同编辑升级请求使用一次性票据，签发接口继续校验 JWT。
                        "/ws/picture/edit",
                        // ⚠️ /user/logout 不排除：需要 JWT 验证当前是谁在退出，防止越权吊销他人 Token
                        // AT 过期时前端拦截器会先刷新再重试；RT 也过期则用户已实际登出
                        "/wechat/**",
                        // 公开资源浏览：未登录用户也可访问主页内容
                        "/picture/list/page/vo",   // 公开图片列表（主页内容）
                        "/document/list/page/vo",  // 公开文档列表（主页内容）
                        "/video/list/page/vo",     // 公开视频列表（主页内容）
                        // "/picture/tag_category",   // 标签分类（主页 sidebar 元数据，无用户隐私数据）
                        // ⚠️ /picture/get/vo/** 不排除：图片可能归属私有空间，
                        //    详情接口需要 UserContext 才能做空间访问权限检查，
                        //    未授权访问私有空间图片将被后端业务层拒绝
                        // === category 可读放行 ===
                        "/category/list/user",
                        // === tag 可读放行 ===
                        // ⚠️ 路径必须与 TagController(@RequestMapping("/tag/user")) 实际映射一致，
                        //    之前误写成 /tag/user/list/pageVO（不存在），导致游客主页标签 40100
                        "/tag/user/list/vo",
                        "/tag/user/suggest",
                        "/tag/user/related",
                        "/tag/user/hot"
                );
        /**
         * 同时明确保留 /user/logout 和 /picture/get/vo/** 的 JWT 保护以防越权；
         * 前端 request.ts 补充无 AT 时直接 reject 不触发刷新的防御逻辑，作为兜底防线避免未登录用户误被重定向到登录页
         */
    }
}
