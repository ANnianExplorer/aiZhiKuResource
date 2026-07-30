package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.WechatPushLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
* @author yzh
* @description 针对表【wechat_push_log(微信模板消息推送记录)】的数据库操作Mapper
* @createDate 2026-07-30 16:24:04
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.WechatPushLog
*/
@Mapper
public interface WechatPushLogMapper extends BaseMapper<WechatPushLog> {

    /**
     * 查询可重试的失败记录（未超过最大重试次数 + 已到下次重试时间）
     */
    @Select("""
        SELECT * FROM wechat_push_log
        WHERE status = 2
          AND retryCount < maxRetryCount
          AND (nextRetryTime IS NULL OR nextRetryTime <= NOW())
        ORDER BY createTime ASC
        LIMIT #{limit}
    """)
    List<WechatPushLog> selectRetryable(@Param("limit") int limit);

    /**
     * 幂等检查：同一事件同一接收者是否已有记录（不限状态）
     * 即使上次失败，也不重复创建新记录——由定时任务统一重试
     */
    @Select("""
                SELECT COUNT(*) FROM wechat_push_log
                WHERE bizType = #{bizType}
                  AND bizId = #{bizId}
                  AND receiverUserId = #{receiverUserId}
            """)
    int countByBizEvent(@Param("bizType") String bizType,
                        @Param("bizId") String bizId,
                        @Param("receiverUserId") Long receiverUserId);

}




