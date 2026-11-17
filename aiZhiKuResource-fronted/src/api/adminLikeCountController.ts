// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /admin/like/count/drain */
export async function drainLikeCount(options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/admin/like/count/drain', {
    method: 'POST',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/like/count/reconcile */
export async function reconcileLikeCount(options?: { [key: string]: any }) {
  return request<API.BaseResponseLikeCountReconcileVO>('/admin/like/count/reconcile', {
    method: 'POST',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /admin/like/count/status */
export async function getLikeCountStatus(options?: { [key: string]: any }) {
  return request<API.BaseResponseLikeCountStatusVO>('/admin/like/count/status', {
    method: 'GET',
    ...(options || {}),
  })
}
