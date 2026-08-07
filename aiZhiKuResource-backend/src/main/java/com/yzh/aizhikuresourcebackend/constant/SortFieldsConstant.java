package com.yzh.aizhikuresourcebackend.constant;

import java.util.List;

/**
 * 分页列表排序字段常量类
 */
public interface SortFieldsConstant {

    String CREAT_TIME = "createTime";
    String LIKE_COUNT = "likeCount";
    String REPLY_COUNT = "replyCount";
    String UPDATE_TIME = "updateTime";

    // 互动与评论类型列表
    List<String> COMMENT_IN_ALLOWED_SORT_FIELDS = List.of(CREAT_TIME, LIKE_COUNT, REPLY_COUNT, UPDATE_TIME);

    // 标签和分类
    List<String> TAG_AND_CATEGORY_ALLOWED_SORT_FIELDS = List.of(CREAT_TIME, UPDATE_TIME);

    // 资源
    List<String> RESOURCE_ALLOWED_SORT_FIELDS = List.of(CREAT_TIME, UPDATE_TIME);

    // 工作流定义
    List<String> WORKFLOW__ALLOWED_SORT_FIELDS = List.of(CREAT_TIME, UPDATE_TIME);

    // 敏感词
    List<String> SENSITIVE_WORD__ALLOWED_SORT_FIELDS = List.of(CREAT_TIME, UPDATE_TIME);

    // AI 审核记录
    List<String> AI_AUDIT_RECORD__ALLOWED_SORT_FIELDS = List.of(CREAT_TIME, UPDATE_TIME);

    // Layer 0 内容安全违规日志（2026-08-07 管理端新增）
    List<String> CONTENT_VIOLATION_LOG__ALLOWED_SORT_FIELDS = List.of(CREAT_TIME, UPDATE_TIME);

    // 违规复核申请（2026-08-07 用户申请 → 管理端人工复核）
    List<String> CONTENT_VIOLATION_APPEAL__ALLOWED_SORT_FIELDS = List.of(CREAT_TIME, UPDATE_TIME);

}