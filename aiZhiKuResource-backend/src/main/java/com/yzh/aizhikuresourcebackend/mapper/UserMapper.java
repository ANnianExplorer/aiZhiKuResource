package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Update;

/**
* @author yzh
* @description 针对表【user(用户)】的数据库操作Mapper
* @createDate 2026-04-12 14:21:04
* @Entity generator.domain.User
*/
@Mapper
public interface UserMapper extends BaseMapper<User> {

    /**
     * tokenVersion 原子自增（UPDATE SET tokenVersion = tokenVersion + 1）
     *
     * 使用原子 SQL 避免并发场景下的竞态条件：
     * 若用 getById + set + updateById，两个线程同时读到旧版本号，
     * 各自 +1 后其中一次会被覆盖，实际只增加了 1 次。
     */
    @Update("UPDATE user SET tokenVersion = tokenVersion + 1 WHERE id = #{userId}")
    int incrementTokenVersion(Long userId);

}




