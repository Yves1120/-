package com.interview.coach.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.coach.entity.WikiPage;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface WikiPageMapper extends BaseMapper<WikiPage> {
}