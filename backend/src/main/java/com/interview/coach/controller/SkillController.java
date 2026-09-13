package com.interview.coach.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.interview.coach.annotation.RateLimit;
import com.interview.coach.common.Result;
import com.interview.coach.entity.Skill;
import com.interview.coach.entity.SkillVersion;
import com.interview.coach.service.SkillService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/skill")
@RequiredArgsConstructor
public class SkillController {

    private final SkillService skillService;

    @GetMapping("/list")
    public Result<Page<Skill>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category) {
        return skillService.getSkillList(page, size, status, category);
    }

    @GetMapping("/my")
    public Result<Page<Skill>> mySkills(
            Authentication authentication,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        Long userId = (Long) authentication.getPrincipal();
        return skillService.getMySkills(userId, page, size);
    }

    // Skill 的增删改在 Service 层校验归属（仅创建者或管理员可操作），这里统一加限流防刷
    @RateLimit(permits = 1.0, message = "操作过于频繁，请稍后重试")
    @PostMapping("/create")
    public Result<Skill> create(@RequestBody Skill skill, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return skillService.createSkill(skill, userId);
    }

    @RateLimit(permits = 1.0, message = "操作过于频繁，请稍后重试")
    @PutMapping("/update")
    public Result<Skill> update(@RequestBody Skill skill, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return skillService.updateSkill(skill, userId);
    }

    @RateLimit(permits = 1.0, message = "操作过于频繁，请稍后重试")
    @PutMapping("/{id}/status")
    public Result<Skill> changeStatus(@PathVariable Long id, @RequestParam String status, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return skillService.changeStatus(id, status, userId);
    }

    @GetMapping("/{id}")
    public Result<Skill> detail(@PathVariable Long id) {
        return skillService.getSkillDetail(id);
    }

    @GetMapping("/{id}/versions")
    public Result<List<SkillVersion>> versions(@PathVariable Long id) {
        return skillService.getSkillVersions(id);
    }

    @RateLimit(permits = 1.0, message = "操作过于频繁，请稍后重试")
    @DeleteMapping("/{id}")
    public Result<String> delete(@PathVariable Long id, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return skillService.deleteSkill(id, userId);
    }
}
