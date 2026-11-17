// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /interaction/favorite */
export async function toggleFavorite(
  body: API.InteractionFavoriteRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/interaction/favorite', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /interaction/like */
export async function toggleLike(
  body: API.InteractionLikeRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/interaction/like', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /interaction/like/commands */
export async function submitLikeCommand(
  body: API.LikeCommandRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseLikeCommandResultVO>('/interaction/like/commands', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /interaction/like/commands/${param0} */
export async function getLikeCommandResult(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getLikeCommandResultParams,
  options?: { [key: string]: any }
) {
  const { requestId: param0, ...queryParams } = params
  return request<API.BaseResponseLikeCommandResultVO>(`/interaction/like/commands/${param0}`, {
    method: 'GET',
    params: { ...queryParams },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /interaction/like/commands/mq */
export async function submitLikeCommandMq(
  body: API.LikeCommandRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseLikeCommandResultVO>('/interaction/like/commands/mq', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /interaction/like/commands/mysql */
export async function submitLikeCommandMysql(
  body: API.LikeCommandRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseLikeCommandResultVO>('/interaction/like/commands/mysql', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /interaction/like/commands/redis */
export async function submitLikeCommandRedis(
  body: API.LikeCommandRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseLikeCommandResultVO>('/interaction/like/commands/redis', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /interaction/like/state */
export async function getLikeState(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getLikeStateParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseLikeStateVO>('/interaction/like/state', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /interaction/likers */
export async function getLikers(body: API.LikerQueryRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponsePageLikerVO>('/interaction/likers', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /interaction/my/favorites */
export async function getMyFavorites(
  body: API.MyFavoriteQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageMyFavoriteVO>('/interaction/my/favorites', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /interaction/my/likes */
export async function getMyLikes(body: API.MyLikeQueryRequest, options?: { [key: string]: any }) {
  return request<API.BaseResponsePageMyLikeVO>('/interaction/my/likes', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /interaction/status */
export async function getStatus(
  // 叠加生成的Param类型 (非body参数swagger默认没有生成对象)
  params: API.getStatusParams,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseInteractionStatusVO>('/interaction/status', {
    method: 'GET',
    params: {
      ...params,
    },
    ...(options || {}),
  })
}
