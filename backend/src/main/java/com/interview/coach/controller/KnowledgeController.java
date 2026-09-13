package com.interview.coach.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.interview.coach.entity.WikiLog;
import com.interview.coach.common.Result;
import com.interview.coach.entity.KnowledgeArticle;
import com.interview.coach.annotation.RateLimit;
import com.interview.coach.service.KnowledgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {

    private final KnowledgeService knowledgeService;

    @GetMapping("/list")
    public Result<Page<KnowledgeArticle>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String position) {
        return knowledgeService.getKnowledgeList(page, size, keyword, category, position);
    }

    @GetMapping("/my")
    public Result<Page<KnowledgeArticle>> myKnowledge(
            Authentication authentication,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        Long userId = (Long) authentication.getPrincipal();
        return knowledgeService.getMyKnowledge(userId, page, size);
    }

    // 创建/更新会异步触发 Wiki 摄入（每篇 2 次 LLM 调用 + 向量化），必须限流防止费用攻击
    @RateLimit(permits = 0.5, message = "创建请求过于频繁，请稍后重试")
    @PostMapping("/create")
    public Result<KnowledgeArticle> create(@RequestBody KnowledgeArticle article, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return knowledgeService.createKnowledge(article, userId);
    }

    @RateLimit(permits = 0.5, message = "更新请求过于频繁，请稍后重试")
    @PutMapping("/update")
    public Result<KnowledgeArticle> update(@RequestBody KnowledgeArticle article, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return knowledgeService.updateKnowledge(article, userId);
    }

    @GetMapping("/{id}")
    public Result<KnowledgeArticle> detail(@PathVariable Long id) {
        return knowledgeService.getKnowledgeDetail(id);
    }

    @RateLimit(permits = 3.0, message = "点赞请求太频繁，请稍后再试")
    @PostMapping("/{id}/like")
    public Result<String> like(@PathVariable Long id) {
        return knowledgeService.likeKnowledge(id);
    }

    @DeleteMapping("/{id}")
    public Result<String> delete(@PathVariable Long id, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return knowledgeService.deleteKnowledge(id, userId);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/wiki/stats")
    public Result<Map<String, Object>> wikiStats() {
        return knowledgeService.getWikiStats();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/wiki/logs")
    public Result<Page<WikiLog>> wikiLogs(@RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return knowledgeService.getWikiLogs(page, size);
    }

    // Wiki 重建会遍历全部文章并触发大量 LLM + 向量化调用，属管理员专属的昂贵破坏性操作
    @PreAuthorize("hasRole('ADMIN')")
    @RateLimit(permits = 0.05, message = "Wiki重建操作过于频繁，请稍后再试")
    @PostMapping("/wiki/rebuild")
    public Result<String> rebuildWiki() {
        return knowledgeService.rebuildWiki();
    }

    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return knowledgeService.getKnowledgeStats();
    }
}
