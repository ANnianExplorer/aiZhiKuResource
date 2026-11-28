// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 GET /user/captcha */
export async function getCaptcha(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getCaptchaParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseCaptchaVO>('/user/captcha', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /user/get/currentUser */
export async function getCurrentUser(options?: { [key: string]: any }) {
  return request<API.BaseResponseUserLoginVO>('/user/get/currentUser', {
    method: 'GET',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/login */
export async function userLogin(body: API.PasswordLoginRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseLoginResult>('/user/login', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/login/email */
export async function emailLogin(body: API.EmailLoginRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseLoginResult>('/user/login/email', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/login/phone */
export async function phoneLogin(body: API.PhoneLoginRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseLoginResult>('/user/login/phone', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/logout */
export async function userLogout(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.userLogoutParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/user/logout', {
    method: 'POST',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/refresh-token */
export async function refreshToken(options?: { [key: string]: any }) {
  return request<API.BaseResponseLoginResult>('/user/refresh-token', {
    method: 'POST',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/register */
export async function userRegister(
  body: API.UserRegisterRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseLong>('/user/register', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/send-verify-code */
export async function sendVerifyCode(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.sendVerifyCodeParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/user/send-verify-code', {
    method: 'POST',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/update */
export async function updateByUser(
  body: API.UserUpdateWrapperRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseUserVO>('/user/update', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}
