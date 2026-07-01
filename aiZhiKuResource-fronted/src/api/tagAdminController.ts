// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /tag/admin/add */
export async function addTag(body: API.TagAddRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseTag>('/tag/admin/add', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/admin/cloud */
export async function getTagCloud(body: API.TagHotCloudRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseListTagCloudVO>('/tag/admin/cloud', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/admin/delete */
export async function deleteTag(body: API.TagDeleteRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/tag/admin/delete', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/admin/hot */
export async function getHotTags(body: API.TagHotCloudRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseListTag>('/tag/admin/hot', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/admin/list/page */
export async function listTags1(body: API.TagQueryRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponsePageTagAdminVO>('/tag/admin/list/page', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/admin/status */
export async function updateTagStatus(
  body: API.TagStatusRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/tag/admin/status', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/admin/sync/rebuildSet */
export async function syncTagResourceSet(options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/tag/admin/sync/rebuildSet', {
    method: 'POST',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/admin/sync/toDbCount */
export async function syncTagResourceCount(options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/tag/admin/sync/toDbCount', {
    method: 'POST',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/admin/update */
export async function updateTag(body: API.TagUpdateRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/tag/admin/update', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}
