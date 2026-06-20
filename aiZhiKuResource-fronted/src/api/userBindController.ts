// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 GET /user/bind/check */
export async function checkCredentialExists(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.checkCredentialExistsParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/user/bind/check', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/bind/email */
export async function bindEmail(body: API.EmailBindRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/user/bind/email', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /user/bind/list */
export async function listCredentials(options?: { [key: string]: any }) {
  return request<API.BaseResponseListUserOauthVO>('/user/bind/list', {
    method: 'GET',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/bind/phone */
export async function bindPhone(body: API.PhoneBindRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/user/bind/phone', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /user/bind/unbind */
export async function unbind(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.unbindParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/user/bind/unbind', {
    method: 'POST',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /user/bind/wechat/qrcode */
export async function getBindWechatQrcode(options?: { [key: string]: any }) {
  return request<API.BaseResponseMapStringString>('/user/bind/wechat/qrcode', {
    method: 'GET',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /user/bind/wechat/status */
export async function checkBindWechatStatus(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.checkBindWechatStatusParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseMapStringObject>('/user/bind/wechat/status', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}
