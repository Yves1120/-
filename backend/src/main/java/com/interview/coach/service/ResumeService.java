package com.interview.coach.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.interview.coach.entity.Resume;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

public interface ResumeService extends IService<Resume> {
    Resume uploadResume(Long userId, MultipartFile file);
    List<Resume> getUserResumes(Long userId);
    Map<String, Object> analyzeResume(Long resumeId);
    boolean verifyIntegrity(Resume resume);
}