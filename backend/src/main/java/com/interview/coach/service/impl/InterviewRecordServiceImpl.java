package com.interview.coach.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.coach.entity.InterviewRecord;
import com.interview.coach.mapper.InterviewRecordMapper;
import com.interview.coach.service.InterviewRecordService;
import org.springframework.stereotype.Service;

@Service
public class InterviewRecordServiceImpl extends ServiceImpl<InterviewRecordMapper, InterviewRecord> implements InterviewRecordService {
}