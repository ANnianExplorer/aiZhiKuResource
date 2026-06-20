// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 GET /wechat/callback */
export async function verify(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.verifyParams,
  options?: { [key: string]: any }
) {
  return request<string>('/wechat/callback', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /wechat/callback */
export async function handleCallback(body: string, options?: { [key: string]: any }) {
  return request<string>('/wechat/callback', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /wechat/login-status */
export async function checkLoginStatus(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.checkLoginStatusParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseMapStringObject>('/wechat/login-status', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /wechat/qrcode */
export async function getLoginQrcode(options?: { [key: string]: any }) {
  return request<API.BaseResponseMapStringString>('/wechat/qrcode', {
    method: 'GET',
    ...(options || {}),
  })
}
