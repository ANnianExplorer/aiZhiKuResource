// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /favorite/folder/add */
export async function addFolder(body: API.FolderAddRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseFavoriteFolderVO>('/favorite/folder/add', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /favorite/folder/delete/${param0} */
export async function deleteFolder(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.deleteFolderParams,
  options?: { [key: string]: any }
) {
  const { id: param0, ...queryParams } = params
  return request<API.BaseResponseBoolean>(`/favorite/folder/delete/${param0}`, {
    method: 'POST',
    params: { ...queryParams },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /favorite/folder/edit */
export async function updateFolder(
  body: API.FolderUpdateRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/favorite/folder/edit', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /favorite/folder/list */
export async function listFolders(options?: { [key: string]: any }) {
  return request<API.BaseResponseListFavoriteFolderVO>('/favorite/folder/list', {
    method: 'POST',
    ...(options || {}),
  })
}
