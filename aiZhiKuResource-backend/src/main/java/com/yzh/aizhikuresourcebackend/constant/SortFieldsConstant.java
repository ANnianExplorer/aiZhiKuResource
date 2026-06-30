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


}