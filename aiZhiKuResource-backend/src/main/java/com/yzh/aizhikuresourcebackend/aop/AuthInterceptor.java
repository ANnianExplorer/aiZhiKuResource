package com.yzh.aizhikuresourcebackend.aop;

import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.config.auth.UserContextDTO;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * 权限切面
 *
 * @since 2026/6/7
 * 原 `AuthInterceptor.doInterceptor()` 调用 `userService.getCurrentUser(request)`，
 * 该方法从 `request.getSession().getAttribute(USER_LOGIN_STATE)` 读取用户。
 * 改为 JWT 后 Session 为空，所有带 `@AuthCheck` 的接口会直接报 `NOT_LOGIN_ERROR`，整个权限体系失效。
 *
 * @author yzh
 * @since 2026/4/12
 **/
@Aspect
@Component
public class AuthInterceptor {

    @Resource
    private UserService userService;

    // AOP 切面，拦截所有带有 @AuthCheck 注解的方法，进行权限校验
    // 什么是AOP ？AOP（Aspect Oriented Programming）即面向切面编程，是一种编程范式，旨在将横切关注点（cross-cutting concerns）从业务逻辑中分离出来。AOP 通过定义切面（aspect）来实现对特定方法的拦截和增强，从而实现日志记录、权限校验、事务管理等功能，而不需要修改业务代码。
    // 怎么用？@Aspect 注解表示这是一个切面类，@Component 注解表示这是一个 Spring 组件，Spring 会自动扫描并注册这个切面。@Resource 注解用于注入 UserService 依赖，以便在切面中进行权限校验。
    // @Before @After @AfterReturning @AfterThrowing @Around 分别表示前置、后置、返回、抛出异常、环绕通知，可以分别定义在方法上，也可以定义在类上，表示对该类的所有方法进行拦截。

    /**
     * 环绕通知，拦截所有带有 @AuthCheck 注解的方法，进行权限校验
     * @param joinPoint 表示被拦截的方法，可以通过 joinPoint.getArgs() 获取方法的参数，通过 joinPoint.proceed() 继续执行被拦截的方法。
     * @param authCheck 表示被拦截的方法的 @AuthCheck 注解，可以通过
     * @return 方法的返回值，如果权限校验通过，则返回被拦截方法的返回值，如果权限校验不通过，则返回错误信息。
     */
    @Around("@annotation(authCheck)")
    public Object doInterceptor(ProceedingJoinPoint joinPoint, AuthCheck authCheck) throws Throwable {
        // 这样写切面的好处是@Around 可以获取到被拦截的方法的参数，然后进行权限校验，如果校验通过，则继续执行被拦截的方法，如果校验不通过，则返回错误信息。
        // 拿到注解中的角色信息
        String mustRole = authCheck.mustRole();
        // 1. 获取当前登录用户
//        RequestAttributes requestAttributes = RequestContextHolder.currentRequestAttributes();
//        HttpServletRequest request = ((ServletRequestAttributes) requestAttributes).getRequest();
//        User currentUser = userService.getCurrentUser(request);// 已经判断了用户是否登录

        // === 适应 jwt 登录方案，改为从统一的 UserContext 中获取当前用户  ===
        // 从 UserContext 获取角色（JwtInterceptor 已验证登录态并设置好）
        UserContextDTO currentUser = UserContext.getOrNull();
        if (currentUser == null) {
            // JwtInterceptor 没有放行此请求（公开接口未走拦截器），则说明未登录
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }

        UserEnums mustRoleEnum = UserEnums.getByValue(mustRole);
        // 2. 权限校验
        // 2.1 不需要权限
        if (mustRoleEnum == null) {
            return joinPoint.proceed();
        }
        // 2.2 需要权限
        // 2.2.1 判断用户是否有权限
        UserEnums currentEnum = UserEnums.getByValue(currentUser.getUserRole());
        if (currentEnum == null) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
        // 2.2.2 需要管理员权限，但用户没有管理员权限
        if (UserEnums.ADMIN.equals(mustRoleEnum) && !UserEnums.ADMIN.equals(currentEnum)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
        // 3. 权限校验通过，继续执行被拦截的方法
        return joinPoint.proceed();
    }

}
