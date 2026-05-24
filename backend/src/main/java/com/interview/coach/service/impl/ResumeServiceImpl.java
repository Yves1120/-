package com.interview.coach.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.coach.entity.Resume;
import com.interview.coach.mapper.ResumeMapper;
import com.interview.coach.service.AiService;
import com.interview.coach.service.ResumeService;
import com.interview.coach.util.FileParserUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ResumeServiceImpl extends ServiceImpl<ResumeMapper, Resume> implements ResumeService {

    private final FileParserUtil fileParserUtil;
    private final AiService aiService;

    @Value("${file.upload.path:./uploads}")
    private String uploadPath;

    private static final List<String> ALLOWED_EXTENSIONS = List.of("pdf", "docx", "doc");

    @Override
    public Resume uploadResume(Long userId, MultipartFile file) {
        try {
            String originalFilename = file.getOriginalFilename();
            String fileExtension = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase();
            String extWithoutDot = fileExtension.substring(1);
            if (!ALLOWED_EXTENSIONS.contains(extWithoutDot)) {
                throw new RuntimeException("不支持的文件类型，仅允许上传 PDF 或 Word 文档");
            }
            if (file.getSize() > 20 * 1024 * 1024) {
                throw new RuntimeException("文件大小不能超过20MB");
            }
            String newFileName = UUID.randomUUID().toString() + fileExtension;

            Path uploadDir = Paths.get(uploadPath);
            if (!Files.exists(uploadDir)) {
                Files.createDirectories(uploadDir);
            }

            Path filePath = uploadDir.resolve(newFileName);
            Files.copy(file.getInputStream(), filePath);

            String parsedContent = fileParserUtil.parseFile(file);

            Resume resume = new Resume();
            resume.setUserId(userId);
            resume.setFileName(originalFilename);
            resume.setFilePath(filePath.toString());
            resume.setFileSize(file.getSize());
            resume.setFileType(fileExtension.substring(1));
            resume.setParsedContent(parsedContent);
            resume.setCreateTime(LocalDateTime.now());
            save(resume);

            return resume;
        } catch (IOException e) {
            throw new RuntimeException("文件上传失败: " + e.getMessage());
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
    public void analyzeResume(Long resumeId) {
        Resume resume = getById(resumeId);
        if (resume == null) {
            throw new RuntimeException("简历不存在");
        }

        String analysis = aiService.analyzeResume(resume.getParsedContent());
        resume.setAiAnalysis(analysis);
        updateById(resume);
    }
}