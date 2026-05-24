package com.interview.coach.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.interview.coach.entity.Resume;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ResumeMapper extends BaseMapper<Resume> {
}