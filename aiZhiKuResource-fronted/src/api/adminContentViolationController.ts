// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /admin/contentViolation/appealHandle */
export async function appealHandle(
  body: API.ContentViolationAppealHandleRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/admin/contentViolation/appealHandle', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/contentViolation/appealPage */
export async function appealPage(
  body: API.ContentViolationAppealQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageContentViolationAppealVO>(
    '/admin/contentViolation/appealPage',
    {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
      },
      data: body,
      ...(options || {}),
    }
  )
}

/** 此处后端没有提供注释 POST /admin/contentViolation/detail */
export async function getViolationDetail(
  body: API.ContentViolationLogDetailRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseContentViolationLogVO>('/admin/contentViolation/detail', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/contentViolation/page */
export async function page(
  body: API.ContentViolationLogQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageContentViolationLogVO>('/admin/contentViolation/page', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/contentViolation/restore */
export async function restore(
  body: API.ContentViolationRestoreRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/admin/contentViolation/restore', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}
