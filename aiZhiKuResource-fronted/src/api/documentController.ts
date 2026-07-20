// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /document/delete */
export async function deleteDocument(body: API.DeleteRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/document/delete', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /document/download/url */
export async function getDocumentDownloadUrl(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getDocumentDownloadUrlParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseString>('/document/download/url', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /document/edit */
export async function editDocument(
  body: API.DocumentEditRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/document/edit', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /document/get */
export async function getDocumentById(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getDocumentByIdParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseDocument>('/document/get', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /document/get/vo */
export async function getDocumentVoById(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getDocumentVOByIdParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseDocumentVO>('/document/get/vo', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /document/list/page */
export async function getDocumentList(
  body: API.DocumentQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageDocument>('/document/list/page', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /document/list/page/vo */
export async function getDocumentVoList(
  body: API.DocumentQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageDocumentVO>('/document/list/page/vo', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /document/list/page/vo/multiLevelCache */
export async function getDocumentVoListByMultiLevelCache(
  body: API.DocumentQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageDocumentVO>('/document/list/page/vo/multiLevelCache', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /document/preview/url */
export async function getDocumentPreviewUrl(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getDocumentPreviewUrlParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseString>('/document/preview/url', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /document/review */
export async function reviewDocument(
  body: API.DocumentReviewRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/document/review', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /document/update */
export async function updateDocument(
  body: API.DocumentUpdateRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/document/update', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /document/upload */
export async function uploadDocument(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.uploadDocumentParams,
  body: {},
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseDocumentVO>('/document/upload', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    params: {
      ...params,
      documentUploadRequest: undefined,
      ...params['documentUploadRequest'],
    },
    data: body,
    ...(options || {}),
  })
}
