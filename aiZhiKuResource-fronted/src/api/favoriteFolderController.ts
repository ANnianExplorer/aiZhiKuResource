// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 PUT /favorite/folder */
export async function updateFolder(
  body: API.FolderUpdateRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/favorite/folder', {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /favorite/folder */
export async function addFolder(body: API.FolderAddRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseFavoriteFolderVO>('/favorite/folder', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 DELETE /favorite/folder/${param0} */
export async function deleteFolder(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.deleteFolderParams,
  options?: { [key: string]: any }
) {
  const { id: param0, ...queryParams } = params
  return request<API.BaseResponseBoolean>(`/favorite/folder/${param0}`, {
    method: 'DELETE',
    params: { ...queryParams },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /favorite/folder/list */
export async function listFolders(options?: { [key: string]: any }) {
  return request<API.BaseResponseListFavoriteFolderVO>('/favorite/folder/list', {
    method: 'GET',
    ...(options || {}),
  })
}
