// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /admin/workflow/approvals */
export async function workflowApprovalPage(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.workflowApprovalPageParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageWorkflowApprovalVO>('/admin/workflow/approvals', {
    method: 'POST',
    params: {
      ...params,
      request: undefined,
      ...params['request'],
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/workflow/approve */
export async function approve(body: API.WorkflowApproveRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponseBoolean>('/admin/workflow/approve', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/workflow/cancel */
export async function cancelPendingWorkflow1(
  body: API.WorkflowCancelRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/admin/workflow/cancel', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/workflow/crossSpaceShare */
export async function crossSpaceShare(
  body: API.CrossSpaceShareRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseLong>('/admin/workflow/crossSpaceShare', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /admin/workflow/definition/${param0} */
export async function getWorkflowDefinitionById(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getWorkflowDefinitionByIdParams,
  options?: { [key: string]: any }
) {
  const { id: param0, ...queryParams } = params
  return request<API.BaseResponseWorkflowDefinition>(`/admin/workflow/definition/${param0}`, {
    method: 'GET',
    params: { ...queryParams },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/workflow/definition/list */
export async function listWorkflowDefinitions(
  body: API.WorkflowDefinitionQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageWorkflowDefinition>('/admin/workflow/definition/list', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/workflow/definition/update */
export async function updateWorkflowDefinition(
  body: API.WorkflowDefinitionUpdateRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/admin/workflow/definition/update', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/workflow/definition/updateStatus */
export async function updateWorkflowDefinitionStatus(
  body: API.WorkflowDefinitionStatusRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/admin/workflow/definition/updateStatus', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /admin/workflow/instance/${param0} */
export async function getWorkflowInstanceById1(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getWorkflowInstanceById1Params,
  options?: { [key: string]: any }
) {
  const { id: param0, ...queryParams } = params
  return request<API.BaseResponseWorkflowInstanceVO>(`/admin/workflow/instance/${param0}`, {
    method: 'GET',
    params: { ...queryParams },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /admin/workflow/instance/list */
export async function listWorkflowInstances(
  body: API.WorkflowInstanceQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageWorkflowInstanceVO>('/admin/workflow/instance/list', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /admin/workflow/instance/stats */
export async function getWorkflowStats(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getWorkflowStatsParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseWorkflowStatsVO>('/admin/workflow/instance/stats', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}
