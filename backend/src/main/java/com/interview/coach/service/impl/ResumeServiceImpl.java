package com.interview.coach.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.coach.entity.Resume;
import com.interview.coach.mapper.ResumeMapper;
import com.interview.coach.service.AiService;
import com.interview.coach.service.ResumeService;
import com.interview.coach.util.FileParserUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ResumeServiceImpl extends ServiceImpl<ResumeMapper, Resume> implements ResumeService {

    private final FileParserUtil fileParserUtil;
    private final AiService aiService;

    @Value("${file.upload.path:./uploads}")
    private String uploadPath;

    @Value("${file.upload.max-size-mb:20}")
    private int maxFileSizeMb;

    @Value("${file.upload.allowed-extensions:pdf,docx,doc}")
    private String allowedExtensions;

    @Override
    public Resume uploadResume(Long userId, MultipartFile file) {
        try {
            String originalFilename = file.getOriginalFilename();
            if (originalFilename == null || !originalFilename.contains(".")) {
                throw new RuntimeException("文件名不合法");
            }
            String fileExtension = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase();
            String extWithoutDot = fileExtension.substring(1);
            List<String> extensions = List.of(allowedExtensions.split(","));
            if (!extensions.contains(extWithoutDot)) {
                throw new RuntimeException("不支持的文件类型，仅允许上传 PDF 或 Word 文档");
            }
            if (file.getSize() > maxFileSizeMb * 1024 * 1024L) {
                throw new RuntimeException("文件大小不能超过" + maxFileSizeMb + "MB");
            }

            byte[] fileBytes = file.getBytes();
            String fileHash = md5Hex(fileBytes);

            LambdaQueryWrapper<Resume> dupWrapper = new LambdaQueryWrapper<>();
            dupWrapper.eq(Resume::getUserId, userId)
                      .eq(Resume::getFileHash, fileHash)
                      .last("LIMIT 1");
            Resume existing = getOne(dupWrapper, false);
            if (existing != null) {
                return existing;
            }

            String newFileName = UUID.randomUUID().toString() + fileExtension;

            Path uploadDir = Paths.get(uploadPath);
            if (!Files.exists(uploadDir)) {
                Files.createDirectories(uploadDir);
            }

            Path filePath = uploadDir.resolve(newFileName);
            Files.write(filePath, fileBytes);

            String parsedContent = fileParserUtil.parseFile(file);

            Resume resume = new Resume();
            resume.setUserId(userId);
            resume.setFileName(originalFilename);
            resume.setFilePath(filePath.toString());
            resume.setFileSize(file.getSize());
            resume.setFileType(fileExtension.substring(1));
            resume.setFileHash(fileHash);
            resume.setParsedContent(parsedContent);
            resume.setCreateTime(LocalDateTime.now());
            save(resume);

            return resume;
        } catch (IOException e) {
            throw new RuntimeException("文件上传失败: " + e.getMessage());
        }
    }

    private String md5Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("MD5计算失败", e);
        }
    }

    @Override
    public List<Resume> getUserResumes(Long userId) {
        LambdaQueryWrapper<Resume> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Resume::getUserId, userId);
        wrapper.orderByDesc(Resume::getCreateTime);
        return list(wrapper);
    }

    @Override
    public Map<String, Object> analyzeResume(Long resumeId) {
        Resume resume = getById(resumeId);
        if (resume == null) {
            throw new RuntimeException("简历不存在");
        }

        verifyIntegrity(resume);

        String analysis = aiService.analyzeResume(resume.getParsedContent());
        Map<String, Object> result = parseAnalysis(analysis);
        resume.setAiAnalysis(analysis);
        resume.setScore((Integer) result.getOrDefault("score", 0));
        updateById(resume);
        return result;
    }

    private Map<String, Object> parseAnalysis(String aiAnalysis) {
        Map<String, Object> result = new HashMap<>();
        result.put("score", 0);
        result.put("strengths", List.of());
        result.put("weaknesses", List.of());
        result.put("suggestions", "分析结果解析失败，请重试");
        try {
            JSONObject json = JSONUtil.parseObj(aiAnalysis);
            result.put("score", json.getInt("score", 0));
            if (json.containsKey("strengths")) {
                JSONArray strengths = json.getJSONArray("strengths");
                if (strengths != null) {
                    result.put("strengths", strengths.stream().map(Object::toString).toList());
                }
            }
            if (json.containsKey("weaknesses")) {
                JSONArray weaknesses = json.getJSONArray("weaknesses");
                if (weaknesses != null) {
                    result.put("weaknesses", weaknesses.stream().map(Object::toString).toList());
                }
            }
            if (json.containsKey("suggestions")) {
                result.put("suggestions", json.getStr("suggestions", ""));
            }
        } catch (Exception e) {
            log.warn("AI分析结果JSON解析失败: {}", e.getMessage());
        }
        return result;
    }

    @Override
    public boolean verifyIntegrity(Resume resume) {
        if (resume.getFileHash() == null || resume.getFilePath() == null) {
            return true;
        }
        try {
            Path existingPath = Paths.get(resume.getFilePath());
            if (!Files.exists(existingPath)) {
                return false;
            }
            byte[] fileBytes = Files.readAllBytes(existingPath);
            String currentHash = md5Hex(fileBytes);
            if (!currentHash.equals(resume.getFileHash())) {
                throw new RuntimeException("简历文件已被篡改，MD5校验失败");
            }
            return true;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            return false;
        }
    }
}