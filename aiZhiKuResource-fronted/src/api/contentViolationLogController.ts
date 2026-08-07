// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /contentViolation/appeal */
export async function appeal(
  body: API.ContentViolationAppealAddRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/contentViolation/appeal', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /contentViolation/myAppealPage */
export async function myAppealPage(
  body: API.ContentViolationAppealQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageContentViolationAppealVO>('/contentViolation/myAppealPage', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /contentViolation/myPage */
export async function myPage(
  body: API.ContentViolationLogQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageContentViolationLogVO>('/contentViolation/myPage', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}
