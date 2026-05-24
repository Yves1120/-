package com.interview.coach.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.interview.coach.entity.JobPosition;

import java.util.List;

public interface JobPositionService extends IService<JobPosition> {
    List<JobPosition> getAllPositions();
}