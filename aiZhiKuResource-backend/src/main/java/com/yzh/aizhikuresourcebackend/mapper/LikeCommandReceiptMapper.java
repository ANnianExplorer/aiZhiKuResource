package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.LikeCommandReceipt;
import org.apache.ibatis.annotations.Mapper;

/**
 * 点赞命令回执 Mapper。
 *
 * <p>全部查询/更新都用 MyBatis-Plus 的 Lambda 条件构造器完成；
 * 幂等冲突由 {@code uk_receipt_user_request} 唯一键兜底。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Mapper
public interface LikeCommandReceiptMapper extends BaseMapper<LikeCommandReceipt> {
}
