package com.interview.coach.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.coach.entity.JobPosition;
import com.interview.coach.mapper.JobPositionMapper;
import com.interview.coach.service.JobPositionService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class JobPositionServiceImpl extends ServiceImpl<JobPositionMapper, JobPosition> implements JobPositionService {

    @Override
    public List<JobPosition> getAllPositions() {
        LambdaQueryWrapper<JobPosition> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(JobPosition::getStatus, 1);
        wrapper.orderByAsc(JobPosition::getSortOrder);
        return list(wrapper);
    }
}