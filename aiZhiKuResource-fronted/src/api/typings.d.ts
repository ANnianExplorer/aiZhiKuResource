declare namespace API {
  type AddSensitiveWordRequest = {
    word?: string
    strategy?: number
  }

  type AdminInteractionVO = {
    id?: number
    targetType?: string
    targetId?: number
    interactionType?: string
    userId?: number
    userName?: string
    userAvatar?: string
    folderId?: number
    folderName?: string
    source?: string
    ip?: string
    userAgent?: string
    createTime?: string
  }

  type AdminRITrendVO = {
    date?: string
    targetType?: string
    likeCount?: number
    favoriteCount?: number
    commentCount?: number
    totalLikeCount?: number
    totalFavoriteCount?: number
    totalCommentCount?: number
  }

  type AdminTopResourceVO = {
    rank?: number
    targetType?: string
    targetId?: number
    targetTitle?: string
    targetThumbnail?: string
    authorName?: string
    likeCount?: number
    favoriteCount?: number
    commentCount?: number
    hotScore?: number
    periodLikeDelta?: number
    periodFavoriteDelta?: number
    periodCommentDelta?: number
    createTime?: string
  }

  type AgentStat = {
    agentName?: string
    suggestion?: string
    cnt?: number
  }

  type AiAuditAgentResult = {
    id?: number
    recordId?: number
    agentName?: string
    suggestion?: string
    score?: number
    confidence?: number
    failed?: number
    reason?: string
    metadata?: any
    createTime?: string
  }

  type AiAuditRecordListRequest = {
    targetType: string
    targetId: number
  }

  type AiAuditRecordQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    targetType?: string
    targetId?: number
    spaceId?: number
    userId?: number
    auditPhase?: string
    finalVerdict?: string
    status?: string
    spaceScope?: string
    searchText?: string
    startTime?: string
    endTime?: string
  }

  type AiAuditRecordVO = {
    id?: number
    bizType?: string
    bizId?: number
    spaceId?: number
    spaceName?: string
    userId?: number
    auditPhase?: string
    finalVerdict?: string
    avgConfidence?: number
    riskPoints?: string[]
    aiSummary?: string
    status?: string
    createTime?: string
    details?: AiAuditAgentResult[]
  }

  type AiAuditStatsVO = {
    dailyStats?: DailyStat[]
    agentStats?: AgentStat[]
  }

  type BaseResponseAiAuditRecordVO = {
    code?: number
    data?: AiAuditRecordVO
    message?: string
  }

  type BaseResponseAiAuditStatsVO = {
    code?: number
    data?: AiAuditStatsVO
    message?: string
  }

  type BaseResponseBoolean = {
    code?: number
    data?: boolean
    message?: string
  }

  type BaseResponseCaptchaVO = {
    code?: number
    data?: CaptchaVO
    message?: string
  }

  type BaseResponseCategoryVO = {
    code?: number
    data?: CategoryVO
    message?: string
  }

  type BaseResponseCommentVO = {
    code?: number
    data?: CommentVO
    message?: string
  }

  type BaseResponseContentViolationLogVO = {
    code?: number
    data?: ContentViolationLogVO
    message?: string
  }

  type BaseResponseCreateOutPaintingTaskResponse = {
    code?: number
    data?: CreateOutPaintingTaskResponse
    message?: string
  }

  type BaseResponseCrossSpaceShareCheckVO = {
    code?: number
    data?: CrossSpaceShareCheckVO
    message?: string
  }

  type BaseResponseDocument = {
    code?: number
    data?: Document
    message?: string
  }

  type BaseResponseDocumentVO = {
    code?: number
    data?: DocumentVO
    message?: string
  }

  type BaseResponseFavoriteFolderVO = {
    code?: number
    data?: FavoriteFolderVO
    message?: string
  }

  type BaseResponseGetOutPaintingTaskResponse = {
    code?: number
    data?: GetOutPaintingTaskResponse
    message?: string
  }

  type BaseResponseInteger = {
    code?: number
    data?: number
    message?: string
  }

  type BaseResponseInteractionStatusVO = {
    code?: number
    data?: InteractionStatusVO
    message?: string
  }

  type BaseResponseLikeCommandResultVO = {
    code?: number
    data?: LikeCommandResultVO
    message?: string
  }

  type BaseResponseLikeCountReconcileVO = {
    code?: number
    data?: LikeCountReconcileVO
    message?: string
  }

  type BaseResponseLikeCountStatusVO = {
    code?: number
    data?: LikeCountStatusVO
    message?: string
  }

  type BaseResponseLikeMqStatusVO = {
    code?: number
    data?: LikeMqStatusVO
    message?: string
  }

  type BaseResponseLikeStateVO = {
    code?: number
    data?: LikeStateVO
    message?: string
  }

  type BaseResponseListAdminRITrendVO = {
    code?: number
    data?: AdminRITrendVO[]
    message?: string
  }

  type BaseResponseListAdminTopResourceVO = {
    code?: number
    data?: AdminTopResourceVO[]
    message?: string
  }

  type BaseResponseListAiAuditRecordVO = {
    code?: number
    data?: AiAuditRecordVO[]
    message?: string
  }

  type BaseResponseListCategoryUserVO = {
    code?: number
    data?: CategoryUserVO[]
    message?: string
  }

  type BaseResponseListCategoryVO = {
    code?: number
    data?: CategoryVO[]
    message?: string
  }

  type BaseResponseListFavoriteFolderVO = {
    code?: number
    data?: FavoriteFolderVO[]
    message?: string
  }

  type BaseResponseListImageSearchResult = {
    code?: number
    data?: ImageSearchResult[]
    message?: string
  }

  type BaseResponseListLong = {
    code?: number
    data?: number[]
    message?: string
  }

  type BaseResponseListPictureVO = {
    code?: number
    data?: PictureVO[]
    message?: string
  }

  type BaseResponseListSo360ImageSearchResult = {
    code?: number
    data?: So360ImageSearchResult[]
    message?: string
  }

  type BaseResponseListSpace = {
    code?: number
    data?: Space[]
    message?: string
  }

  type BaseResponseListSpaceCategoryAnalyzeResponse = {
    code?: number
    data?: SpaceCategoryAnalyzeResponse[]
    message?: string
  }

  type BaseResponseListSpaceLevel = {
    code?: number
    data?: SpaceLevel[]
    message?: string
  }

  type BaseResponseListSpaceSizeAnalyzeResponse = {
    code?: number
    data?: SpaceSizeAnalyzeResponse[]
    message?: string
  }

  type BaseResponseListSpaceTagAnalyzeResponse = {
    code?: number
    data?: SpaceTagAnalyzeResponse[]
    message?: string
  }

  type BaseResponseListSpaceUserAnalyzeResponse = {
    code?: number
    data?: SpaceUserAnalyzeResponse[]
    message?: string
  }

  type BaseResponseListSpaceUserVO = {
    code?: number
    data?: SpaceUserVO[]
    message?: string
  }

  type BaseResponseListString = {
    code?: number
    data?: string[]
    message?: string
  }

  type BaseResponseListTag = {
    code?: number
    data?: Tag[]
    message?: string
  }

  type BaseResponseListTagCloudVO = {
    code?: number
    data?: TagCloudVO[]
    message?: string
  }

  type BaseResponseListTagVO = {
    code?: number
    data?: TagVO[]
    message?: string
  }

  type BaseResponseListUserOauthVO = {
    code?: number
    data?: UserOauthVO[]
    message?: string
  }

  type BaseResponseLoginResult = {
    code?: number
    data?: LoginResult
    message?: string
  }

  type BaseResponseLong = {
    code?: number
    data?: number
    message?: string
  }

  type BaseResponseMapStringObject = {
    code?: number
    data?: Record<string, any>
    message?: string
  }

  type BaseResponseMapStringString = {
    code?: number
    data?: Record<string, any>
    message?: string
  }

  type BaseResponsePageAdminInteractionVO = {
    code?: number
    data?: PageAdminInteractionVO
    message?: string
  }

  type BaseResponsePageAiAuditRecordVO = {
    code?: number
    data?: PageAiAuditRecordVO
    message?: string
  }

  type BaseResponsePageCategoryVO = {
    code?: number
    data?: PageCategoryVO
    message?: string
  }

  type BaseResponsePageCommentAdminVO = {
    code?: number
    data?: PageCommentAdminVO
    message?: string
  }

  type BaseResponsePageCommentVO = {
    code?: number
    data?: PageCommentVO
    message?: string
  }

  type BaseResponsePageContentViolationAppealVO = {
    code?: number
    data?: PageContentViolationAppealVO
    message?: string
  }

  type BaseResponsePageContentViolationLogVO = {
    code?: number
    data?: PageContentViolationLogVO
    message?: string
  }

  type BaseResponsePageDocument = {
    code?: number
    data?: PageDocument
    message?: string
  }

  type BaseResponsePageDocumentVO = {
    code?: number
    data?: PageDocumentVO
    message?: string
  }

  type BaseResponsePageLikerVO = {
    code?: number
    data?: PageLikerVO
    message?: string
  }

  type BaseResponsePageMyCommentVO = {
    code?: number
    data?: PageMyCommentVO
    message?: string
  }

  type BaseResponsePageMyFavoriteVO = {
    code?: number
    data?: PageMyFavoriteVO
    message?: string
  }

  type BaseResponsePageMyLikeVO = {
    code?: number
    data?: PageMyLikeVO
    message?: string
  }

  type BaseResponsePagePicture = {
    code?: number
    data?: PagePicture
    message?: string
  }

  type BaseResponsePagePictureVO = {
    code?: number
    data?: PagePictureVO
    message?: string
  }

  type BaseResponsePageResourceInteractionStatsVO = {
    code?: number
    data?: PageResourceInteractionStatsVO
    message?: string
  }

  type BaseResponsePageSensitiveWord = {
    code?: number
    data?: PageSensitiveWord
    message?: string
  }

  type BaseResponsePageSpace = {
    code?: number
    data?: PageSpace
    message?: string
  }

  type BaseResponsePageSpaceVO = {
    code?: number
    data?: PageSpaceVO
    message?: string
  }

  type BaseResponsePageTagAdminVO = {
    code?: number
    data?: PageTagAdminVO
    message?: string
  }

  type BaseResponsePageUserVO = {
    code?: number
    data?: PageUserVO
    message?: string
  }

  type BaseResponsePageVideo = {
    code?: number
    data?: PageVideo
    message?: string
  }

  type BaseResponsePageVideoVO = {
    code?: number
    data?: PageVideoVO
    message?: string
  }

  type BaseResponsePageWorkflowApprovalVO = {
    code?: number
    data?: PageWorkflowApprovalVO
    message?: string
  }

  type BaseResponsePageWorkflowDefinition = {
    code?: number
    data?: PageWorkflowDefinition
    message?: string
  }

  type BaseResponsePageWorkflowInstanceVO = {
    code?: number
    data?: PageWorkflowInstanceVO
    message?: string
  }

  type BaseResponsePicture = {
    code?: number
    data?: Picture
    message?: string
  }

  type BaseResponsePictureVO = {
    code?: number
    data?: PictureVO
    message?: string
  }

  type BaseResponseResourceInteractionStatsVO = {
    code?: number
    data?: ResourceInteractionStatsVO
    message?: string
  }

  type BaseResponseSpace = {
    code?: number
    data?: Space
    message?: string
  }

  type BaseResponseSpaceUsageAnalyzeResponse = {
    code?: number
    data?: SpaceUsageAnalyzeResponse
    message?: string
  }

  type BaseResponseSpaceUser = {
    code?: number
    data?: SpaceUser
    message?: string
  }

  type BaseResponseSpaceVO = {
    code?: number
    data?: SpaceVO
    message?: string
  }

  type BaseResponseString = {
    code?: number
    data?: string
    message?: string
  }

  type BaseResponseTag = {
    code?: number
    data?: Tag
    message?: string
  }

  type BaseResponseUser = {
    code?: number
    data?: User
    message?: string
  }

  type BaseResponseUserLoginVO = {
    code?: number
    data?: UserLoginVO
    message?: string
  }

  type BaseResponseUserVO = {
    code?: number
    data?: UserVO
    message?: string
  }

  type BaseResponseVideo = {
    code?: number
    data?: Video
    message?: string
  }

  type BaseResponseVideoUploadCredential = {
    code?: number
    data?: VideoUploadCredential
    message?: string
  }

  type BaseResponseVideoVO = {
    code?: number
    data?: VideoVO
    message?: string
  }

  type BaseResponseWorkflowDefinition = {
    code?: number
    data?: WorkflowDefinition
    message?: string
  }

  type BaseResponseWorkflowInstanceVO = {
    code?: number
    data?: WorkflowInstanceVO
    message?: string
  }

  type BaseResponseWorkflowStatsVO = {
    code?: number
    data?: WorkflowStatsVO
    message?: string
  }

  type CaptchaVO = {
    captchaKey?: string
    base64Image?: string
  }

  type CategoryAddRequest = {
    name: string
    parentId?: number
    icon?: string
    coverImage?: string
    description?: string
    sortOrder?: number
  }

  type CategoryBatchStatusRequest = {
    ids: number[]
    status: number
  }

  type CategoryDeleteRequest = {
    id?: number
  }

  type CategoryQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    name?: string
    searchText?: string
    parentId?: number
    creatorId?: number
    level?: number
    icon?: string
    coverImage?: string
    description?: string
    resourceCount?: number
    status?: number
    startEditTime?: string
    endEditTime?: string
  }

  type CategoryStatusRequest = {
    id?: number
    status?: number
  }

  type CategoryUpdateRequest = {
    id?: number
    name: string
    icon?: string
    coverImage?: string
    description?: string
    sortOrder?: number
  }

  type CategoryUserVO = {
    id?: number
    name?: string
    icon?: string
    description?: string
    resourceCount?: number
    children?: CategoryUserVO[]
  }

  type CategoryVO = {
    id?: number
    name?: string
    parentId?: number
    level?: number
    icon?: string
    coverImage?: string
    creatorId?: number
    user?: UserVO
    description?: string
    sortOrder?: number
    resourceCount?: number
    status?: number
    children?: CategoryVO[]
    createTime?: string
    updateTime?: string
  }

  type checkBindWechatStatusParams = {
    sceneId: string
  }

  type checkCredentialExistsParams = {
    type: string
    identifier: string
  }

  type checkCrossSpaceShareParams = {
    bizType: string
    bizId: number
  }

  type checkLoginStatusParams = {
    sceneId: string
  }

  type CommentAddRequest = {
    targetType: string
    targetId: number
    content: string
    contentFormat?: string
    images?: string[]
    parentId?: number
    replyToUserId?: number
    replyToCommentId?: number
  }

  type CommentAdminVO = {
    id?: number
    targetType?: string
    targetId?: number
    userId?: number
    userName?: string
    userAvatar?: string
    content?: string
    contentFormat?: string
    images?: string[]
    parentId?: number
    rootId?: number
    replyToUserId?: number
    replyToUserName?: string
    depth?: number
    likeCount?: number
    replyCount?: number
    status?: number
    reviewMessage?: string
    reviewerId?: number
    reviewerName?: string
    reviewTime?: string
    reportCount?: number
    source?: string
    ip?: string
    isTop?: number
    isFeatured?: number
    isEdited?: number
    editCount?: number
    hotScore?: number
    targetTitle?: string
    targetThumbnail?: string
    createTime?: string
  }

  type CommentDeleteRequest = {
    id?: number
  }

  type CommentLikeRequest = {
    commentId: number
  }

  type CommentQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    parentId?: number
    rootId?: number
    content?: string
    targetType?: string
    targetId?: number
    commentUserId?: number
    startTime?: string
    endTime?: string
    status?: number
    reviewMessage?: string
    reviewerId?: number
    reviewerName?: string
    reviewTime?: string
  }

  type CommentReviewRequest = {
    commentId?: number
    status?: number
    reviewMessage?: string
  }

  type CommentUpdateRequest = {
    id?: number
    content: string
  }

  type CommentVO = {
    id?: number
    targetType?: string
    targetId?: number
    userId?: number
    userName?: string
    userAvatar?: string
    content?: string
    contentFormat?: string
    images?: string[]
    parentId?: number
    rootId?: number
    replyToUserId?: number
    replyToUserName?: string
    replyToCommentId?: number
    depth?: number
    likeCount?: number
    replyCount?: number
    isTop?: number
    isFeatured?: number
    liked?: boolean
    isEdited?: number
    editCount?: number
    editTime?: string
    targetTitle?: string
    targetThumbnail?: string
    createTime?: string
    replies?: CommentVO[]
  }

  type ContentViolationAppealAddRequest = {
    targetType: string
    targetId: number
    violationLogId: number
    reason: string
  }

  type ContentViolationAppealHandleRequest = {
    appealId: number
    action: string
    remark?: string
  }

  type ContentViolationAppealQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    userId?: number
    targetType?: string
    targetId?: number
    status?: string
    startTime?: string
    endTime?: string
  }

  type ContentViolationAppealVO = {
    id?: number
    userId?: number
    userName?: string
    targetType?: string
    targetId?: number
    violationLogId?: number
    spaceId?: number
    resourceTitle?: string
    resourceThumbnail?: string
    reason?: string
    status?: string
    handledBy?: number
    handledAt?: string
    remark?: string
    createTime?: string
    updateTime?: string
  }

  type ContentViolationLogDetailRequest = {
    logId: number
  }

  type ContentViolationLogQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    targetType?: string
    targetId?: number
    userId?: number
    scanType?: string
    riskLevel?: string
    handledAction?: string
    restored?: boolean
    appealStatus?: string
    startTime?: string
    endTime?: string
  }

  type ContentViolationLogVO = {
    id?: number
    targetType?: string
    targetId?: number
    userId?: number
    spaceId?: number
    userName?: string
    resourceTitle?: string
    resourceThumbnail?: string
    scanType?: string
    riskLevel?: string
    riskLabels?: string[]
    subLabel?: string
    score?: number
    imsRequestId?: string
    handledAction?: string
    handledAt?: string
    restoredBy?: number
    restoredAt?: string
    restored?: boolean
    recheckStatus?: string
    appealStatus?: string
    appealRemark?: string
    createTime?: string
    updateTime?: string
  }

  type ContentViolationRestoreRequest = {
    logId: number
  }

  type CreateOutPaintingTaskResponse = {
    output?: Output
    code?: string
    message?: string
    requestId?: string
  }

  type createPictureEditTicketParams = {
    pictureId: number
  }

  type CreatePictureOutPaintingTaskRequest = {
    pictureId?: number
    parameters?: Parameters
  }

  type CrossSpaceShareCheckVO = {
    shared?: boolean
    targetSpaceId?: number
    targetSpaceName?: string
  }

  type CrossSpaceShareRequest = {
    sourceBizType: string
    sourceBizId: number
    sourceSpaceId: number
    targetSpaceId: number
  }

  type DailyStat = {
    day?: string
    finalVerdict?: string
    cnt?: number
    avgConf?: number
    highConfCnt?: number
    midConfCnt?: number
    lowConfCnt?: number
  }

  type deleteFolderParams = {
    id: number
  }

  type DeleteRequest = {
    id?: number
  }

  type DeleteSensitiveWordRequest = {
    id?: number
  }

  type detailParams = {
    recordId: number
  }

  type Document = {
    id?: number
    userId?: number
    spaceId?: number
    categoryId?: number
    title?: string
    description?: string
    url?: string
    thumbnailUrl?: string
    fileSize?: number
    fileFormat?: string
    sha256?: string
    pageCount?: number
    wordCount?: number
    tags?: any
    color?: string
    metadata?: any
    visibility?: string
    reviewStatus?: number
    reviewMessage?: string
    reviewerId?: number
    reviewTime?: string
    publishTime?: string
    viewCount?: number
    downloadCount?: number
    isTop?: number
    isFeatured?: number
    createTime?: string
    editTime?: string
    updateTime?: string
    isDelete?: number
    targetType?: 'PICTURE' | 'DOCUMENT' | 'VIDEO'
    targetId?: number
  }

  type DocumentEditRequest = {
    id: number
    title?: string
    description?: string
    categoryId?: number
    tags?: string[]
    visibility?: string
  }

  type DocumentQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    title?: string
    searchText?: string
    fileFormat?: string
    categoryId?: number
    tags?: string[]
    reviewStatus?: number
    spaceId?: number
    visibility?: string
    userId?: number
    startTime?: string
    endTime?: string
    bePublic?: boolean
    beSpace?: boolean
  }

  type DocumentReviewRequest = {
    id?: number
    reviewStatus?: number
    reviewMessage?: string
  }

  type DocumentUpdateRequest = {
    id: number
    title?: string
    description?: string
    categoryId?: number
    tags?: string[]
  }

  type DocumentUploadRequest = {
    id?: number
    title: string
    spaceId?: number
    visibility?: string
  }

  type DocumentVO = {
    id?: number
    userId?: number
    spaceId?: number
    categoryId?: number
    categoryName?: string
    title?: string
    description?: string
    url?: string
    previewUrl?: string
    thumbnailUrl?: string
    fileSize?: number
    fileFormat?: string
    pageCount?: number
    wordCount?: number
    reviewStatus?: number
    reviewMessage?: string
    shareForbidden?: boolean
    visibility?: string
    publishTime?: string
    createTime?: string
    editTime?: string
    updateTime?: string
    user?: UserVO
    tags?: TagVO[]
    permissionList?: string[]
  }

  type downloadParams = {
    filePath: string
  }

  type EmailBindRequest = {
    email?: string
    verifyCode?: string
  }

  type EmailLoginRequest = {
    deviceId?: string
    email?: string
    verifyCode?: string
    confirmRegister?: boolean
    loginType?: string
  }

  type FavoriteFolderVO = {
    id?: number
    name?: string
    description?: string
    coverImage?: string
    isDefault?: number
    resourceCount?: number
    sortOrder?: number
    isPrivate?: number
    createTime?: string
  }

  type FolderAddRequest = {
    name: string
    description?: string
    coverImage?: string
    isPrivate?: number
  }

  type FolderUpdateRequest = {
    id?: number
    name?: string
    description?: string
    coverImage?: string
    isPrivate?: number
  }

  type getCaptchaParams = {
    oldKey?: string
  }

  type getCategoryDetailParams = {
    id: number
  }

  type getCategoryStatusParams = {
    id: number
  }

  type getDocumentByIdParams = {
    id: number
  }

  type getDocumentDownloadUrlParams = {
    id: number
  }

  type getDocumentPreviewUrlParams = {
    id: number
  }

  type getDocumentVOByIdParams = {
    id: number
  }

  type getLikeCommandResultParams = {
    requestId: string
  }

  type getLikeStateParams = {
    targetType: string
    targetId: string
    freshCount?: boolean
  }

  type GetOutPaintingTaskResponse = {
    requestId?: string
    output?: Output
  }

  type getOutPaintingTaskResultParams = {
    taskId: string
  }

  type getPictureByIdParams = {
    id: number
  }

  type getPictureVOByIdParams = {
    id: number
  }

  type getSpaceByIdParams = {
    id: number
  }

  type getSpaceVOByIdParams = {
    id: number
  }

  type getStatusParams = {
    targetType: string
    targetId: number
  }

  type getUserByIdParams = {
    id: number
  }

  type getUserVoByIdParams = {
    id: number
  }

  type getVideoByIdParams = {
    id: number
  }

  type getVideoVoByIdParams = {
    id: number
  }

  type getWorkflowDefinitionByIdParams = {
    id: number
  }

  type getWorkflowInstanceById1Params = {
    id: number
  }

  type getWorkflowInstanceByIdParams = {
    id: number
  }

  type getWorkflowStatsParams = {
    spaceId?: number
  }

  type ImageSearchResult = {
    thumbUrl?: string
    fromUrl?: string
  }

  type InteractionFavoriteRequest = {
    targetType: string
    targetId: number
    folderId?: number
  }

  type InteractionLikeRequest = {
    targetType: string
    targetId: number
  }

  type InteractionQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    interactionType?: string
    targetType?: string
    targetId?: number
    source?: string
    ip?: string
    userId?: number
    createTime?: string
    updateTime?: string
  }

  type InteractionStatusRequest = {
    targetType: string
    targetId: number
  }

  type InteractionStatusVO = {
    liked?: boolean
    favorited?: boolean
    likeCount?: number
    favoriteCount?: number
  }

  type InteractionTrendRequest = {
    targetType?: string
    startDate: string
    endDate: string
  }

  type LikeCommandRequest = {
    requestId?: string
    targetType?: string
    targetId?: string
    liked?: boolean
    expectedVersion?: string
  }

  type LikeCommandResultVO = {
    requestId?: string
    status?:
      | 'PROCESSING'
      | 'ACCEPTED'
      | 'UNKNOWN'
      | 'APPLIED'
      | 'CONFLICT'
      | 'REJECTED'
      | 'KEY_REUSED'
    resultVersion?: string
    resultLiked?: boolean
    changed?: boolean
  }

  type LikeCountReconcileVO = {
    status?: string
    scanned?: number
    mismatched?: number
    updated?: number
    skippedPending?: number
    diffAbsSum?: number
    durationMs?: number
    startedAt?: string
    finishedAt?: string
  }

  type LikeCountStatusVO = {
    enabled?: boolean
    drainEnabled?: boolean
    reconcileEnabled?: boolean
    pendingFields?: number
    walPending?: boolean
    batchEnabled?: boolean
    pendingReceipts?: number
    oldestPendingSeconds?: number
  }

  type LikeMqStatusVO = {
    enabled?: boolean
    consumerEnabled?: boolean
    monitorEnabled?: boolean
    topic?: string
    consumerGroup?: string
    online?: boolean
    healthy?: boolean
    lag?: number
    retryLag?: number
    maxLag?: number
    sampledAt?: number
  }

  type LikerQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    targetType: string
    targetId: number
  }

  type LikerVO = {
    id?: number
    userId?: number
    userName?: string
    userAvatar?: string
    createTime?: string
  }

  type LikeStateVO = {
    managed?: boolean
    liked?: boolean
    version?: string
    likeCount?: string
  }

  type listTagsParams = {
    targetType?: string
  }

  type LoginResult = {
    accessToken?: string
    refreshToken?: string
    user?: UserLoginVO
    status?: string
  }

  type MyCommentQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    targetType?: string
    startTime?: string
    endTime?: string
  }

  type MyCommentVO = {
    id?: number
    targetType?: string
    targetId?: number
    userId?: number
    content?: string
    contentFormat?: string
    images?: string[]
    parentId?: number
    rootId?: number
    replyToUserId?: number
    replyToUserName?: string
    replyToCommentId?: number
    depth?: number
    likeCount?: number
    replyCount?: number
    isTop?: number
    isFeatured?: number
    liked?: boolean
    status?: number
    reviewMessage?: string
    createTime?: string
  }

  type MyFavoriteQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    targetType?: string
    folderId?: number
    searchText?: string
  }

  type MyFavoriteVO = {
    id?: number
    targetType?: string
    targetId?: number
    createTime?: string
    targetTitle?: string
    targetThumbnail?: string
    targetFileFormat?: string
    folderId?: number
  }

  type MyLikeQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    searchText?: string
    targetType?: string
  }

  type MyLikeVO = {
    id?: number
    targetType?: string
    targetId?: number
    createTime?: string
    targetTitle?: string
    targetThumbnail?: string
    targetFileFormat?: string
  }

  type OrderItem = {
    column?: string
    asc?: boolean
  }

  type Output = {
    taskId?: string
    taskStatus?: string
  }

  type PageAdminInteractionVO = {
    records?: AdminInteractionVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageAiAuditRecordVO = {
    records?: AiAuditRecordVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageCategoryVO = {
    records?: CategoryVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageCommentAdminVO = {
    records?: CommentAdminVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageCommentVO = {
    records?: CommentVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageContentViolationAppealVO = {
    records?: ContentViolationAppealVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageContentViolationLogVO = {
    records?: ContentViolationLogVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageDocument = {
    records?: Document[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageDocumentVO = {
    records?: DocumentVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageLikerVO = {
    records?: LikerVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageMyCommentVO = {
    records?: MyCommentVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageMyFavoriteVO = {
    records?: MyFavoriteVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageMyLikeVO = {
    records?: MyLikeVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PagePicture = {
    records?: Picture[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PagePictureVO = {
    records?: PictureVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageResourceInteractionStatsVO = {
    records?: ResourceInteractionStatsVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageSensitiveWord = {
    records?: SensitiveWord[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageSpace = {
    records?: Space[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageSpaceVO = {
    records?: SpaceVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageTagAdminVO = {
    records?: TagAdminVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageUserVO = {
    records?: UserVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageVideo = {
    records?: Video[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageVideoVO = {
    records?: VideoVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageWorkflowApprovalVO = {
    records?: WorkflowApprovalVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageWorkflowDefinition = {
    records?: WorkflowDefinition[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type PageWorkflowInstanceVO = {
    records?: WorkflowInstanceVO[]
    total?: number
    size?: number
    current?: number
    orders?: OrderItem[]
    optimizeCountSql?: any
    searchCount?: any
    optimizeJoinOfCountSql?: boolean
    maxLimit?: number
    countId?: string
    pages?: number
  }

  type Parameters = {
    angle?: number
    outputRatio?: string
    topOffset?: number
    bottomOffset?: number
    leftOffset?: number
    rightOffset?: number
    bestQuality?: boolean
    limitImageSize?: boolean
    addWatermark?: boolean
    xScale?: number
    yScale?: number
  }

  type PasswordLoginRequest = {
    deviceId?: string
    userAccount?: string
    userPassword?: string
    captchaKey?: string
    captchaCode?: string
    loginType?: string
  }

  type PhoneBindRequest = {
    phone?: string
    verifyCode?: string
  }

  type PhoneLoginRequest = {
    deviceId?: string
    phone?: string
    verifyCode?: string
    confirmRegister?: boolean
    loginType?: string
  }

  type Picture = {
    id?: number
    url?: string
    name?: string
    introduction?: string
    category?: string
    categoryId?: number
    tags?: string
    picSize?: number
    picWidth?: number
    picHeight?: number
    picScale?: number
    picFormat?: string
    userId?: number
    createTime?: string
    editTime?: string
    updateTime?: string
    isDelete?: number
    reviewStatus?: number
    reviewMessage?: string
    reviewerId?: number
    reviewerName?: string
    reviewTime?: string
    thumbnailUrl?: string
    spaceId?: number
    picColor?: string
    visibility?: string
    publishTime?: string
    targetType?: 'PICTURE' | 'DOCUMENT' | 'VIDEO'
    title?: string
    targetId?: number
  }

  type PictureEditByBatchRequest = {
    pictureIdList?: number[]
    spaceId?: number
    category?: string
    categoryId?: number
    tags?: string[]
    nameRule?: string
    visibility?: string
  }

  type PictureEditRequest = {
    id?: number
    name?: string
    introduction?: string
    category?: string
    categoryId?: number
    tags?: string[]
    visibility?: string
  }

  type PictureQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    name?: string
    introduction?: string
    category?: string
    categoryId?: number
    tags?: string[]
    picSize?: number
    picWidth?: number
    picHeight?: number
    picScale?: number
    picFormat?: string
    searchText?: string
    userId?: number
    reviewStatus?: number
    reviewMessage?: string
    reviewerId?: number
    reviewerName?: string
    spaceId?: number
    startEditTime?: string
    endEditTime?: string
    bePublic?: boolean
    beSpace?: boolean
    visibility?: string
  }

  type PictureReviewRequest = {
    id?: number
    reviewStatus?: number
    reviewMessage?: string
  }

  type PictureUpdateRequest = {
    id?: number
    name?: string
    introduction?: string
    category?: string
    categoryId?: number
    tags?: string[]
  }

  type PictureUploadByBatchRequest = {
    searchText?: string
    count?: number
    namePrefix?: string
  }

  type PictureUploadRequest = {
    id?: number
    fileUrl?: string
    picName?: string
    spaceId?: number
    picColor?: string
    visibility?: string
  }

  type PictureVO = {
    id?: number
    url?: string
    name?: string
    introduction?: string
    tags?: string[]
    category?: string
    categoryId?: number
    picSize?: number
    picWidth?: number
    picHeight?: number
    picScale?: number
    picFormat?: string
    userId?: number
    createTime?: string
    editTime?: string
    updateTime?: string
    user?: UserVO
    thumbnailUrl?: string
    spaceId?: number
    picColor?: string
    visibility?: string
    reviewStatus?: number
    shareForbidden?: boolean
    publishTime?: string
    accessUrl?: string
    permissionList?: string[]
  }

  type QuerySensitiveWordRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    strategy?: number
    status?: number
    searchText?: string
    startTime?: string
    endTime?: string
  }

  type ResourceInteractionStatsVO = {
    id?: number
    interactionType?: string
    targetType?: string
    targetId?: number
    targetTitle?: string
    targetThumbnail?: string
    source?: string
    ip?: string
    userId?: number
    authorName?: string
    likeCount?: number
    favoriteCount?: number
    commentCount?: number
    hotScore?: number
    recentLikeCount?: number
    recentFavoriteCount?: number
    recentCommentCount?: number
    createTime?: string
    updateTime?: string
  }

  type ResourceSearchByTagsRequest = {
    targetType?: string
    tagIds?: number[]
    limit?: number
  }

  type ResourceTagSetRequest = {
    targetType: string
    targetId: number
    tags?: string[]
  }

  type ResourceTagsQueryRequest = {
    targetType?: string
    targetId?: number
  }

  type ResourceTagVO = {
    targetType?: string
    targetId?: number
    tagId?: number
  }

  type SearchPictureByColorRequest = {
    picColor?: string
    spaceId?: number
  }

  type SearchPictureByPictureRequest = {
    pictureId?: number
  }

  type sendVerifyCodeParams = {
    type: string
    target: string
  }

  type SensitiveWord = {
    id?: number
    word?: string
    strategy?: number
    status?: number
    isDelete?: number
    createTime?: string
    updateTime?: string
  }

  type So360ImageSearchResult = {
    imgUrl?: string
    title?: string
    imgkey?: string
    http?: string
    https?: string
  }

  type Space = {
    id?: number
    spaceName?: string
    spaceLevel?: number
    maxSize?: number
    maxCount?: number
    totalSize?: number
    totalCount?: number
    userId?: number
    createTime?: string
    editTime?: string
    updateTime?: string
    spaceType?: number
    isDelete?: number
  }

  type SpaceAddRequest = {
    spaceName?: string
    spaceLevel?: number
    spaceType?: number
  }

  type SpaceCategoryAnalyzeRequest = {
    spaceId?: number
    queryPublic?: boolean
    queryAll?: boolean
  }

  type SpaceCategoryAnalyzeResponse = {
    category?: string
    count?: number
    totalSize?: number
  }

  type SpaceEditRequest = {
    id?: number
    spaceName?: string
  }

  type SpaceLevel = {
    value?: number
    text?: string
    maxCount?: number
    maxSize?: number
  }

  type SpaceQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    userId?: number
    spaceName?: string
    spaceLevel?: number
    spaceType?: number
  }

  type SpaceRankAnalyzeRequest = {
    topN?: number
  }

  type SpaceSizeAnalyzeRequest = {
    spaceId?: number
    queryPublic?: boolean
    queryAll?: boolean
  }

  type SpaceSizeAnalyzeResponse = {
    sizeRange?: string
    count?: number
  }

  type SpaceTagAnalyzeRequest = {
    spaceId?: number
    queryPublic?: boolean
    queryAll?: boolean
  }

  type SpaceTagAnalyzeResponse = {
    tag?: string
    count?: number
  }

  type SpaceUpdateRequest = {
    id?: number
    spaceName?: string
    spaceLevel?: number
    maxSize?: number
    maxCount?: number
  }

  type SpaceUsageAnalyzeRequest = {
    spaceId?: number
    queryPublic?: boolean
    queryAll?: boolean
  }

  type SpaceUsageAnalyzeResponse = {
    usedSize?: number
    maxSize?: number
    sizeUsageRatio?: number
    usedCount?: number
    maxCount?: number
    countUsageRatio?: number
  }

  type SpaceUser = {
    id?: number
    spaceId?: number
    userId?: number
    spaceRole?: string
    createTime?: string
    updateTime?: string
  }

  type SpaceUserAddRequest = {
    spaceId?: number
    userId?: number
    spaceRole?: string
  }

  type SpaceUserAnalyzeRequest = {
    spaceId?: number
    queryPublic?: boolean
    queryAll?: boolean
    userId?: number
    timeDimension?: string
  }

  type SpaceUserAnalyzeResponse = {
    period?: string
    count?: number
  }

  type SpaceUserEditRequest = {
    id?: number
    spaceRole?: string
  }

  type SpaceUserQueryRequest = {
    id?: number
    spaceId?: number
    userId?: number
    spaceRole?: string
  }

  type SpaceUserVO = {
    id?: number
    spaceId?: number
    userId?: number
    spaceRole?: string
    createTime?: string
    updateTime?: string
    user?: UserVO
    space?: SpaceVO
  }

  type SpaceVO = {
    id?: number
    spaceName?: string
    spaceLevel?: number
    maxSize?: number
    maxCount?: number
    totalSize?: number
    totalCount?: number
    userId?: number
    createTime?: string
    editTime?: string
    updateTime?: string
    user?: UserVO
    spaceType?: number
    permissionList?: string[]
  }

  type statsParams = {
    days?: number
  }

  type StatusSensitiveWordRequest = {
    id?: number
    status?: number
  }

  type Tag = {
    id?: number
    name?: string
    icon?: string
    color?: string
    description?: string
    resourceCount?: number
    source?: string
    creatorId?: number
    status?: number
    isOfficial?: number
    createTime?: string
    editTime?: string
    updateTime?: string
    isDelete?: number
  }

  type TagAddRequest = {
    name: string
    icon?: string
    color?: string
    description?: string
    source?: string
    isOfficial?: number
  }

  type TagAdminVO = {
    id?: number
    name?: string
    icon?: string
    color?: string
    description?: string
    resourceCount?: number
    source?: string
    status?: number
    isOfficial?: number
    creatorId?: number
    creator?: UserVO
    resourceTag?: ResourceTagVO[]
    createTime?: string
    editTime?: string
    updateTime?: string
  }

  type TagCloudVO = {
    id?: number
    name?: string
    color?: string
    count?: number
    weight?: number
  }

  type TagDeleteRequest = {
    id: number
  }

  type TagHotCloudRequest = {
    targetType?: string
    limit?: number
    noCache?: boolean
  }

  type TagQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    name?: string
    icon?: string
    color?: string
    description?: string
    resourceCount?: number
    source?: string
    creatorId?: number
    status?: number
    isOfficial?: number
    searchText?: string
    startTime?: string
    endTime?: string
  }

  type TagRelatedRequest = {
    tagId?: number
    limit?: number
  }

  type TagStatusRequest = {
    id?: number
    status?: number
  }

  type TagSuggestRequest = {
    prefix?: string
    limit?: number
  }

  type TagUpdateRequest = {
    id: number
    name?: string
    icon?: string
    color?: string
    description?: string
    isOfficial?: number
    source?: string
  }

  type TagVO = {
    id?: number
    name?: string
    icon?: string
    color?: string
    description?: string
    resourceCount?: number
    isOfficial?: number
  }

  type TopResourceRequest = {
    targetType?: string
    period?: string
    limit?: number
  }

  type unbindParams = {
    type: string
  }

  type UpdateSensitiveWordRequest = {
    id?: number
    word?: string
    strategy?: number
  }

  type uploadDocumentParams = {
    documentUploadRequest: DocumentUploadRequest
  }

  type uploadPictureParams = {
    pictureUploadRequest: PictureUploadRequest
  }

  type User = {
    id?: number
    userAccount?: string
    userPassword?: string
    userName?: string
    userAvatar?: string
    userProfile?: string
    userRole?: string
    editTime?: string
    createTime?: string
    updateTime?: string
    isDelete?: number
    phone?: string
    email?: string
    loginFailCount?: number
    lockUntil?: string
    tokenVersion?: number
    needResetPassword?: number
  }

  type UserAddRequest = {
    userName?: string
    userAccount?: string
    userAvatar?: string
    userProfile?: string
    userRole?: string
  }

  type UserLoginVO = {
    id?: number
    userAccount?: string
    userName?: string
    userAvatar?: string
    userProfile?: string
    userRole?: string
    editTime?: string
    createTime?: string
    updateTime?: string
    needResetPassword?: number
  }

  type userLogoutParams = {
    deviceId?: string
  }

  type UserOauthVO = {
    id?: number
    userId?: number
    oauthType?: string
    openId?: string
    unionId?: string
    createTime?: string
    updateTime?: string
  }

  type UserOnlyUpdateRequest = {
    id?: number
    userAccount?: string
    userName?: string
    userAvatar?: string
    userProfile?: string
    editTime?: string
    createTime?: string
    updateTime?: string
  }

  type UserPasswordEditRequest = {
    id?: number
    oldPassword?: string
    newPassword?: string
    checkPassword?: string
  }

  type UserQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    userName?: string
    userAccount?: string
    userProfile?: string
    userRole?: string
  }

  type UserRegisterRequest = {
    userAccount: string
    userPassword: string
    checkPassword: string
    captchaKey: string
    captchaCode: string
  }

  type UserUpdateRequest = {
    id?: number
    userName?: string
    userAvatar?: string
    userProfile?: string
    userRole?: string
  }

  type UserUpdateWrapperRequest = {
    updateRequest?: UserOnlyUpdateRequest
    editRequest?: UserPasswordEditRequest
  }

  type UserVO = {
    id?: number
    userAccount?: string
    userName?: string
    userAvatar?: string
    userProfile?: string
    userRole?: string
    createTime?: string
    updateTime?: string
  }

  type verifyParams = {
    signature: string
    timestamp: string
    nonce: string
    echostr: string
  }

  type Video = {
    id?: number
    userId?: number
    spaceId?: number
    categoryId?: number
    title?: string
    description?: string
    url?: string
    hlsUrl?: string
    thumbnailUrl?: string
    fileSize?: number
    fileFormat?: string
    fileMd5?: string
    width?: number
    height?: number
    duration?: number
    bitrate?: number
    retryCount?: number
    transcodeStatus?: string
    transcodeMode?: string
    transcodeTaskId?: string
    tags?: any
    metadata?: any
    visibility?: string
    reviewStatus?: number
    reviewMessage?: string
    reviewerId?: number
    reviewTime?: string
    publishTime?: string
    viewCount?: number
    downloadCount?: number
    isTop?: number
    isFeatured?: number
    createTime?: string
    editTime?: string
    updateTime?: string
    isDelete?: number
    targetType?: 'PICTURE' | 'DOCUMENT' | 'VIDEO'
    targetId?: number
  }

  type VideoEditRequest = {
    id: number
    title: string
    description?: string
    categoryId?: number
    tags?: string[]
    visibility?: string
  }

  type VideoQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    title?: string
    searchText?: string
    fileFormat?: string
    categoryId?: number
    tags?: string[]
    reviewStatus?: number
    spaceId?: number
    visibility?: string
    transcodeStatus?: string
    transcodeMode?: string
    userId?: number
    startTime?: string
    endTime?: string
    bePublic?: boolean
    beSpace?: boolean
  }

  type VideoReviewRequest = {
    id?: number
    reviewStatus?: number
    reviewMessage?: string
  }

  type VideoUpdateRequest = {
    id: number
    title?: string
    description?: string
    categoryId?: number
    tags?: string[]
  }

  type VideoUploadCredential = {
    signature?: string
    uploadUrl?: string
    expireTime?: number
  }

  type VideoUploadRequest = {
    id?: number
    title: string
    spaceId?: number
    visibility?: string
  }

  type VideoVO = {
    id?: number
    userId?: number
    spaceId?: number
    categoryId?: number
    url?: string
    categoryName?: string
    title?: string
    description?: string
    thumbnailUrl?: string
    fileSize?: number
    fileFormat?: string
    duration?: number
    width?: number
    height?: number
    transcodeStatus?: string
    reviewStatus?: number
    reviewMessage?: string
    shareForbidden?: boolean
    visibility?: string
    publishTime?: string
    createTime?: string
    editTime?: string
    updateTime?: string
    user?: UserVO
    tags?: TagVO[]
    permissionList?: string[]
    playUrl?: string
    transcodeMode?: string
    playTicket?: string
    vodFileId?: string
  }

  type workflowApprovalPageParams = {
    request: WorkflowApprovalQueryRequest
  }

  type WorkflowApprovalQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    instanceId?: number
    step?: number
    stepName?: string
    approverType?: string
    approverId?: number
    action?: string
    searchText?: string
    startTime?: string
    endTime?: string
  }

  type WorkflowApprovalVO = {
    id?: number
    instanceId?: number
    step?: number
    stepName?: string
    approverTypeText?: string
    approverId?: number
    action?: string
    actionText?: string
    comment?: string
    createTime?: string
    approver?: UserVO
  }

  type WorkflowApproveRequest = {
    instanceId: number
    approved?: boolean
    comment?: string
  }

  type WorkflowCancelRequest = {
    bizType: string
    bizId: number
    reason: string
  }

  type WorkflowDefinition = {
    id?: number
    name?: string
    type?: string
    description?: string
    config?: any
    status?: number
    createTime?: string
    updateTime?: string
    isDelete?: number
  }

  type WorkflowDefinitionQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    type?: string
    searchText?: string
    startTime?: string
    endTime?: string
  }

  type WorkflowDefinitionStatusRequest = {
    id: number
    status: number
  }

  type WorkflowDefinitionUpdateRequest = {
    id?: number
    name?: string
    type?: string
    description?: string
    config?: WorkflowStep[]
  }

  type WorkflowInstanceQueryRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    id?: number
    targetType?: string
    targetId?: number
    status?: string
    applicantId?: number
    definitionId?: number
    spaceId?: number
    spaceScope?: string
    searchText?: string
    startTime?: string
    endTime?: string
  }

  type WorkflowInstanceVO = {
    id?: number
    bizType?: string
    bizId?: number
    applicantId?: number
    spaceId?: number
    currentStep?: number
    status?: string
    aiSuggestion?: string
    aiAuditSummary?: string
    aiVerdict?: string
    aiAvgConfidence?: number
    createTime?: string
    updateTime?: string
    statusText?: string
    currentStepName?: string
    resourceTitle?: string
    resourceThumbnail?: string
    applicant?: UserVO
    spaceName?: string
    approvalRecords?: WorkflowApprovalVO[]
  }

  type WorkflowMyListRequest = {
    current?: number
    pageSize?: number
    sortField?: string
    sortOrder?: string
    queryType?: string
    bizType?: string
  }

  type WorkflowRevokeRequest = {
    bizType: string
    bizId: number
  }

  type WorkflowStatsVO = {
    pending?: number
    approved?: number
    rejected?: number
    canceled?: number
  }

  type WorkflowStep = {
    step?: number
    name?: string
    approverType?: string
    required?: boolean
  }
}
