package com.interview.coach.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.coach.entity.User;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> {
}