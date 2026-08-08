package com.interview.coach.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.interview.coach.common.BusinessException;
import com.interview.coach.entity.Resume;
import com.interview.coach.mapper.ResumeMapper;
import com.interview.coach.service.AiService;
import com.interview.coach.service.ResumeService;
import com.interview.coach.util.FileParserUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
    @Transactional
    public Resume uploadResume(Long userId, MultipartFile file) {
        Path writtenPath = null;
        try {
            String originalFilename = file.getOriginalFilename();
            if (originalFilename == null || !originalFilename.contains(".")) {
                throw new BusinessException("文件名不合法");
            }
            String fileExtension = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase();
            String extWithoutDot = fileExtension.substring(1);
            List<String> extensions = List.of(allowedExtensions.split(","));
            if (!extensions.contains(extWithoutDot)) {
                throw new BusinessException("不支持的文件类型，仅允许上传 PDF 或 Word 文档");
            }
            if (file.getSize() > maxFileSizeMb * 1024 * 1024L) {
                throw new BusinessException("文件大小不能超过" + maxFileSizeMb + "MB");
            }

            byte[] fileBytes = file.getBytes();
            // 校验文件魔数（文件头），防止通过改扩展名上传伪装文件
            validateFileMagic(fileBytes, extWithoutDot);
            String fileHash = sha256Hex(fileBytes);

            LambdaQueryWrapper<Resume> dupWrapper = new LambdaQueryWrapper<>();
            dupWrapper.eq(Resume::getUserId, userId)
                      .eq(Resume::getFileHash, fileHash)
                      .last("LIMIT 1");
            Resume existing = getOne(dupWrapper, false);
            if (existing != null) {
                return existing;
            }

            // 先在内存中解析，解析成功后再落盘，避免损坏/恶意文件残留在服务器
            String parsedContent = fileParserUtil.parseFile(file);

            String newFileName = UUID.randomUUID().toString() + fileExtension;
            // 使用绝对路径，避免不同启动目录下文件分散存储
            Path uploadDir = Paths.get(uploadPath).toAbsolutePath().normalize();
            if (!Files.exists(uploadDir)) {
                Files.createDirectories(uploadDir);
            }

            writtenPath = uploadDir.resolve(newFileName);
            Files.write(writtenPath, fileBytes);

            Resume resume = new Resume();
            resume.setUserId(userId);
            resume.setFileName(originalFilename);
            resume.setFilePath(writtenPath.toString());
            resume.setFileSize(file.getSize());
            resume.setFileType(fileExtension.substring(1));
            resume.setFileHash(fileHash);
            resume.setParsedContent(parsedContent);
            resume.setCreateTime(LocalDateTime.now());
            save(resume);

            return resume;
        } catch (BusinessException | IllegalArgumentException e) {
            // 业务/参数异常：尚未落盘，直接抛出
            throw e;
        } catch (IOException e) {
            // IO 异常：回滚事务并清理可能已落盘的孤儿文件
            cleanOrphanFile(writtenPath);
            log.error("简历上传IO异常", e);
            throw new BusinessException("文件上传失败，请稍后重试");
        } catch (RuntimeException e) {
            // 数据库等运行时异常：回滚事务并清理孤儿文件后重新抛出
            cleanOrphanFile(writtenPath);
            throw e;
        } catch (Exception e) {
            // 其他受检异常：回滚事务、清理孤儿文件并包装为运行时异常
            cleanOrphanFile(writtenPath);
            throw new RuntimeException(e);
        }
    }

    /**
     * 校验文件魔数是否与扩展名匹配。
     */
    private void validateFileMagic(byte[] data, String extWithoutDot) {
        if (data == null || data.length < 4) {
            throw new BusinessException("文件内容为空或已损坏");
        }
        switch (extWithoutDot) {
            case "pdf" -> {
                // %PDF
                if (data[0] != 0x25 || data[1] != 0x50 || data[2] != 0x44 || data[3] != 0x46) {
                    throw new BusinessException("文件内容与扩展名不匹配，不是有效的 PDF 文件");
                }
            }
            case "docx" -> {
                // ZIP 魔数 PK\x03\x04
                if (data[0] != 0x50 || data[1] != 0x4B || data[2] != 0x03 || data[3] != 0x04) {
                    throw new BusinessException("文件内容与扩展名不匹配，不是有效的 DOCX 文件");
                }
            }
            case "doc" -> {
                // OLE2 复合文档魔数 D0 CF 11 E0
                if (data[0] != (byte) 0xD0 || data[1] != (byte) 0xCF
                        || data[2] != (byte) 0x11 || data[3] != (byte) 0xE0) {
                    throw new BusinessException("文件内容与扩展名不匹配，不是有效的 DOC 文件");
                }
            }
            default -> throw new BusinessException("不支持的文件类型");
        }
    }

    private void cleanOrphanFile(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.warn("清理孤儿文件失败: {}", path);
        }
    }

    private String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("哈希计算失败", e);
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
            throw new BusinessException("简历不存在");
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
            String currentHash = sha256Hex(fileBytes);
            // 使用恒定时间比较，防止时序攻击
            if (!MessageDigest.isEqual(
                    currentHash.getBytes(StandardCharsets.UTF_8),
                    resume.getFileHash().getBytes(StandardCharsets.UTF_8))) {
                throw new BusinessException("简历文件已被篡改，SHA-256校验失败");
            }
            return true;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            return false;
        }
    }
}