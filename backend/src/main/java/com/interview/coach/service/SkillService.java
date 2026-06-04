package com.interview.coach.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.interview.coach.common.Result;
import com.interview.coach.entity.Skill;
import com.interview.coach.entity.SkillVersion;
import com.interview.coach.mapper.SkillMapper;
import com.interview.coach.mapper.SkillVersionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SkillService {

    private final SkillMapper skillMapper;
    private final SkillVersionMapper skillVersionMapper;

    public Result<Page<Skill>> getSkillList(int page, int size, String status, String category) {
        LambdaQueryWrapper<Skill> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isEmpty()) {
            wrapper.eq(Skill::getStatus, status);
        }
        if (category != null && !category.isEmpty()) {
            wrapper.eq(Skill::getCategory, category);
        }
        wrapper.orderByDesc(Skill::getUpdateTime);
        Page<Skill> result = skillMapper.selectPage(new Page<>(page, size), wrapper);
        return Result.success(result);
    }

    public Result<Page<Skill>> getMySkills(Long userId, int page, int size) {
        LambdaQueryWrapper<Skill> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Skill::getCreatedBy, userId).orderByDesc(Skill::getUpdateTime);
        Page<Skill> result = skillMapper.selectPage(new Page<>(page, size), wrapper);
        return Result.success(result);
    }

    @Transactional
    public Result<Skill> createSkill(Skill skill, Long userId) {
        skill.setCreatedBy(userId);
        skill.setStatus("DRAFT");
        skill.setVersion("v1.0.0");
        skillMapper.insert(skill);

        SkillVersion version = new SkillVersion();
        version.setSkillId(skill.getId());
        version.setVersion("v1.0.0");
        version.setPromptTemplate(skill.getPromptTemplate());
        version.setChangeLog("初始版本");
        version.setUpdatedBy(userId);
        skillVersionMapper.insert(version);

        log.info("Skill创建成功: id={}, name={}", skill.getId(), skill.getName());
        return Result.success(skill);
    }

    @Transactional
    public Result<Skill> updateSkill(Skill skill, Long userId) {
        Skill existing = skillMapper.selectById(skill.getId());
        if (existing == null) {
            return Result.error("Skill不存在");
        }
        if (!userId.equals(existing.getCreatedBy()) && !isAdmin(userId)) {
            return Result.forbidden("无权修改他人的Skill");
        }

        String[] parts = existing.getVersion().replace("v", "").split("\\.");
        int major = Integer.parseInt(parts[0]);
        int minor = Integer.parseInt(parts[1]);
        int patch = Integer.parseInt(parts[2]) + 1;
        String newVersion = "v" + major + "." + minor + "." + patch;

        skill.setVersion(newVersion);
        skill.setStatus("DRAFT");
        skillMapper.updateById(skill);

        SkillVersion version = new SkillVersion();
        version.setSkillId(skill.getId());
        version.setVersion(newVersion);
        version.setPromptTemplate(skill.getPromptTemplate());
        version.setChangeLog("迭代更新");
        version.setUpdatedBy(userId);
        skillVersionMapper.insert(version);

        log.info("Skill迭代更新: id={}, version={}", skill.getId(), newVersion);
        return Result.success(skill);
    }

    @Transactional
    public Result<Skill> changeStatus(Long skillId, String newStatus, Long userId) {
        Skill skill = skillMapper.selectById(skillId);
        if (skill == null) {
            return Result.error("Skill不存在");
        }

        if (!isValidStatusTransition(skill.getStatus(), newStatus)) {
            return Result.error("不允许从 " + skill.getStatus() + " 变更到 " + newStatus);
        }

        skill.setStatus(newStatus);
        if ("PUBLISHED".equals(newStatus)) {
            skill.setPublishedAt(LocalDateTime.now());
        }
        skillMapper.updateById(skill);

        log.info("Skill状态变更: id={}, {} → {}", skillId, skill.getStatus(), newStatus);
        return Result.success(skill);
    }

    public Result<Skill> getSkillDetail(Long skillId) {
        Skill skill = skillMapper.selectById(skillId);
        if (skill == null) {
            return Result.error("Skill不存在");
        }
        return Result.success(skill);
    }

    public Result<List<SkillVersion>> getSkillVersions(Long skillId) {
        LambdaQueryWrapper<SkillVersion> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SkillVersion::getSkillId, skillId).orderByDesc(SkillVersion::getCreateTime);
        return Result.success(skillVersionMapper.selectList(wrapper));
    }

    @Transactional
    public Result<String> deleteSkill(Long skillId, Long userId) {
        Skill skill = skillMapper.selectById(skillId);
        if (skill == null) {
            return Result.error("Skill不存在");
        }
        if (!userId.equals(skill.getCreatedBy()) && !isAdmin(userId)) {
            return Result.forbidden("无权删除他人的Skill");
        }
        skillMapper.deleteById(skillId);
        skillVersionMapper.delete(new LambdaQueryWrapper<SkillVersion>()
                .eq(SkillVersion::getSkillId, skillId));
        log.info("Skill删除成功: id={}, name={}", skillId, skill.getName());
        return Result.success("删除成功");
    }

    private boolean isValidStatusTransition(String from, String to) {
        return switch (from) {
            case "DRAFT" -> "REVIEWING".equals(to);
            case "REVIEWING" -> "PUBLISHED".equals(to) || "DRAFT".equals(to);
            case "PUBLISHED" -> "DEPRECATED".equals(to);
            case "DEPRECATED" -> "DRAFT".equals(to);
            default -> false;
        };
    }

    private boolean isAdmin(Long userId) {
        return userId != null && userId <= 1;
    }
}
