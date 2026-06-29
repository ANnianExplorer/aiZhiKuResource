// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /comment/admin/list */
export async function getComments1(
  body: API.CommentQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageCommentAdminVO>('/comment/admin/list', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /comment/admin/review */
export async function deleteComment1(
  body: API.CommentReviewRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/comment/admin/review', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /comment/admin/syncReplyCount */
export async function syncReplyCount(options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/comment/admin/syncReplyCount', {
    method: 'POST',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /comment/admin/updateLikeCount */
export async function updateLikeCount(options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/comment/admin/updateLikeCount', {
    method: 'POST',
    ...(options || {}),
  })
}
