// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /video/delete */
export async function deleteVideo(body: API.DeleteRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/video/delete', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /video/edit */
export async function editVideo(body: API.VideoEditRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/video/edit', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /video/get */
export async function getVideoById(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getVideoByIdParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseVideo>('/video/get', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /video/get/vo */
export async function getVideoVoById(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getVideoVoByIdParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseVideoVO>('/video/get/vo', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /video/list/page */
export async function getVideoList(body: API.VideoQueryRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponsePageVideo>('/video/list/page', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /video/list/page/vo */
export async function getVideoVoList(
  body: API.VideoQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageVideoVO>('/video/list/page/vo', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /video/list/page/vo/multiLevelCache */
export async function getVideoVoListByMultiLevelCache(
  body: API.VideoQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageVideoVO>('/video/list/page/vo/multiLevelCache', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /video/review */
export async function reviewVideo(body: API.VideoReviewRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/video/review', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /video/update */
export async function updateVideo(body: API.VideoUpdateRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/video/update', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /video/upload */
export async function uploadVideo(
  body: {
    request?: API.VideoUploadRequest
  },
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseVideoVO>('/video/upload', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /video/upload/credential */
export async function getUploadCredential(options?: { [key: string]: any }) {
  return request<API.BaseResponseVideoUploadCredential>('/video/upload/credential', {
    method: 'GET',
    ...(options || {}),
  })
}
