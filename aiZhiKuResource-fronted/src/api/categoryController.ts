// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /category/add */
export async function addCategory(body: API.CategoryAddRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseCategoryVO>('/category/add', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /category/delete */
export async function deleteCategory(
  body: API.CategoryDeleteRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/category/delete', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /category/get/${param0} */
export async function getCategoryDetail(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getCategoryDetailParams,
  options?: { [key: string]: any }
) {
  const { id: param0, ...queryParams } = params
  return request<API.BaseResponseCategoryVO>(`/category/get/${param0}`, {
    method: 'POST',
    params: { ...queryParams },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /category/get/status */
export async function getCategoryStatus(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getCategoryStatusParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseInteger>('/category/get/status', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /category/list/page */
export async function listCategoryPage(
  body: API.CategoryQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageCategoryVO>('/category/list/page', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /category/list/tree */
export async function listCategoryTree(options?: { [key: string]: any }) {
  return request<API.BaseResponseListCategoryVO>('/category/list/tree', {
    method: 'GET',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /category/list/user */
export async function listCategoryForUser(options?: { [key: string]: any }) {
  return request<API.BaseResponseListCategoryUserVO>('/category/list/user', {
    method: 'GET',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /category/sync/resourceCount */
export async function syncResourceCount(options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/category/sync/resourceCount', {
    method: 'POST',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /category/update */
export async function updateCategory(
  body: API.CategoryUpdateRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/category/update', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /category/update/status */
export async function updateCategoryStatus(
  body: API.CategoryStatusRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/category/update/status', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /category/update/status/batch */
export async function updateCategoryStatusBatch(
  body: API.CategoryBatchStatusRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/category/update/status/batch', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}
