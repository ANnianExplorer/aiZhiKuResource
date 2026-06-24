// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /admin/interaction/list/page */
export async function getInteractionList(
  body: API.InteractionQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageAdminInteractionVO>('/admin/interaction/list/page', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/interaction/stats */
export async function getResourceStats(
  body: API.InteractionStatusRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseResourceInteractionStatsVO>('/admin/interaction/stats', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/interaction/stats/page */
export async function getResourceStatsPage(
  body: API.InteractionQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageResourceInteractionStatsVO>('/admin/interaction/stats/page', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/interaction/sync */
export async function syncInteractionCount(options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/admin/interaction/sync', {
    method: 'POST',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/interaction/top */
export async function getTopResources(
  body: API.TopResourceRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseListAdminTopResourceVO>('/admin/interaction/top', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/interaction/trend */
export async function getInteractionTrend(
  body: API.InteractionTrendRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseListAdminRITrendVO>('/admin/interaction/trend', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}
