package com.interview.coach.controller;

import com.interview.coach.annotation.RateLimit;
import com.interview.coach.common.Result;
import com.interview.coach.entity.Resume;
import com.interview.coach.service.ResumeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/resume")
@RequiredArgsConstructor
public class ResumeController {

    private final ResumeService resumeService;

    @RateLimit(permits = 2.0, message = "上传请求太频繁，请稍后再试")
    @PostMapping("/upload")
    public Result<Resume> uploadResume(Authentication authentication, @RequestParam("file") MultipartFile file) {
        Long userId = (Long) authentication.getPrincipal();
        Resume resume = resumeService.uploadResume(userId, file);
        return Result.success(resume);
    }

    @GetMapping("/list")
    public Result<List<Resume>> getUserResumes(Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return Result.success(resumeService.getUserResumes(userId));
    }

    @GetMapping("/{id}")
    public Result<Resume> getResume(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        Resume resume = resumeService.getById(id);
        if (resume == null || !resume.getUserId().equals(userId)) {
            return Result.error("无权查看该简历");
        }
        return Result.success(resume);
    }

    @RateLimit(permits = 1.0, message = "AI分析请求太频繁，请稍后再试")
    @PostMapping("/{id}/analyze")
    public Result<Map<String, Object>> analyzeResume(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        Resume resume = resumeService.getById(id);
        if (resume == null || !resume.getUserId().equals(userId)) {
            return Result.error("无权操作该简历");
        }
        Map<String, Object> analysis = resumeService.analyzeResume(id);
        return Result.success(analysis);
    }

    @DeleteMapping("/{id}")
    public Result<Void> deleteResume(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        Resume resume = resumeService.getById(id);
        if (resume == null || !resume.getUserId().equals(userId)) {
            return Result.error("无权删除该简历");
        }
        resumeService.removeById(id);
        return Result.success();
    }

    @GetMapping("/{id}/verify")
    public Result<Map<String, Object>> verifyResume(Authentication authentication, @PathVariable Long id) {
        Long userId = (Long) authentication.getPrincipal();
        Resume resume = resumeService.getById(id);
        if (resume == null || !resume.getUserId().equals(userId)) {
            return Result.error("无权操作该简历");
        }
        Map<String, Object> result = new HashMap<>();
        try {
            boolean valid = resumeService.verifyIntegrity(resume);
            result.put("valid", valid);
            result.put("fileHash", resume.getFileHash());
            result.put("fileName", resume.getFileName());
        } catch (RuntimeException e) {
            result.put("valid", false);
            result.put("reason", e.getMessage());
        }
        return Result.success(result);
    }
}