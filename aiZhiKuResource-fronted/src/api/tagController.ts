// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /tag/user/hot */
export async function getHotTagsVo(body: API.TagHotCloudRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseListTagVO>('/tag/user/hot', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/user/list/vo */
export async function listTags(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.listTagsParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseListTagVO>('/tag/user/list/vo', {
    method: 'POST',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/user/related */
export async function getRelatedTags(
  body: API.TagRelatedRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseListTagVO>('/tag/user/related', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/user/resource/list */
export async function getResourceTags(
  body: API.ResourceTagsQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseListTagVO>('/tag/user/resource/list', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/user/resource/search */
export async function searchResourceIdsByTags(
  body: API.ResourceSearchByTagsRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseListLong>('/tag/user/resource/search', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/user/resource/set */
export async function setResourceTags(
  body: API.ResourceTagSetRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/tag/user/resource/set', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /tag/user/suggest */
export async function suggestTags(body: API.TagSuggestRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseListTagVO>('/tag/user/suggest', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}
