// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 GET /admin/ai-audit/${param0} */
export async function detail(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.detailParams,
  options?: { [key: string]: any }
) {
  const { recordId: param0, ...queryParams } = params
  return request<API.BaseResponseAiAuditRecordVO>(`/admin/ai-audit/${param0}`, {
    method: 'GET',
    params: { ...queryParams },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/ai-audit/list */
export async function list(body: API.AiAuditRecordListRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseListAiAuditRecordVO>('/admin/ai-audit/list', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/ai-audit/list/page */
export async function listByPage(
  body: API.AiAuditRecordQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageAiAuditRecordVO>('/admin/ai-audit/list/page', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /admin/ai-audit/stats */
export async function stats(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.statsParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseAiAuditStatsVO>('/admin/ai-audit/stats', {
    method: 'GET',
    params: {
      // days has a default value: 7
      days: '7',
      ...params,
    },
    ...(options || {}),
  })
}
