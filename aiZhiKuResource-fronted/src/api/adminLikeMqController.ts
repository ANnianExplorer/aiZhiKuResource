// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 GET /admin/like/mq/status */
export async function getLikeMqStatus(options?: { [key: string]: any }) {
  return request<API.BaseResponseLikeMqStatusVO>('/admin/like/mq/status', {
    method: 'GET',
    ...(options || {}),
  })
}
