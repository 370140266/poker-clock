package com.pokerclock.service.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pokerclock.model.entity.PointUser;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface PointUserMapper extends BaseMapper<PointUser> {

    /**
     * 原子地增减积分，避免并发调整覆盖余额；扣减后余额不能为负。
     */
    @Update("UPDATE points_user SET balance = balance + #{delta}, updated_at = #{now} "
            + "WHERE id = #{id} AND active = 1 AND balance + #{delta} >= 0")
    int adjustBalance(@Param("id") Long id, @Param("delta") long delta, @Param("now") long now);
}
