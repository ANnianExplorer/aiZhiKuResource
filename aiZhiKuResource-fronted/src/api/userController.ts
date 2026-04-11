// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 GET /user/test */
export async function getLoginUserUsingGet(options?: { [key: string]: any }) {
  return request<string>('/user/test', {
    method: 'GET',
    ...(options || {}),
  })
}
