// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 GET /admin/sensitive-word/actives */
export async function listActiveWord(options?: { [key: string]: any }) {
  return request<API.BaseResponseListString>('/admin/sensitive-word/actives', {
    method: 'GET',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/sensitive-word/add */
export async function add(body: API.AddSensitiveWordRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/admin/sensitive-word/add', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/sensitive-word/delete */
export async function deleteUsingPost(
  body: API.DeleteSensitiveWordRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/admin/sensitive-word/delete', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/sensitive-word/list/page */
export async function listPage(
  body: API.QuerySensitiveWordRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageSensitiveWord>('/admin/sensitive-word/list/page', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/sensitive-word/update */
export async function update(
  body: API.UpdateSensitiveWordRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/admin/sensitive-word/update', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/sensitive-word/update/status */
export async function updateStatus(
  body: API.StatusSensitiveWordRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/admin/sensitive-word/update/status', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}
