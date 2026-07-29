// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 GET /workflow/${param0} */
export async function getWorkflowInstanceById(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getWorkflowInstanceByIdParams,
  options?: { [key: string]: any }
) {
  const { id: param0, ...queryParams } = params
  return request<API.BaseResponseWorkflowInstanceVO>(`/workflow/${param0}`, {
    method: 'GET',
    params: { ...queryParams },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /workflow/cross-space-share/check */
export async function checkCrossSpaceShare(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.checkCrossSpaceShareParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseCrossSpaceShareCheckVO>('/workflow/cross-space-share/check', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /workflow/myApply */
export async function listForApplicant(
  body: API.WorkflowMyListRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageWorkflowInstanceVO>('/workflow/myApply', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /workflow/revoke */
export async function cancelPendingWorkflow(
  body: API.WorkflowRevokeRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/workflow/revoke', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}
