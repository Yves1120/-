package com.interview.coach.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.interview.coach.agent.WikiCompilerService;
import com.interview.coach.common.Result;
import com.interview.coach.entity.KnowledgeArticle;
import com.interview.coach.entity.WikiLog;
import com.interview.coach.entity.WikiPage;
import com.interview.coach.mapper.WikiLinkMapper;
import com.interview.coach.mapper.WikiLogMapper;
import com.interview.coach.mapper.WikiPageMapper;
import com.interview.coach.mapper.KnowledgeArticleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class KnowledgeService {

    private final KnowledgeArticleMapper knowledgeArticleMapper;
    private final WikiCompilerService wikiCompilerService;
    private final WikiPageMapper wikiPageMapper;
    private final WikiLinkMapper wikiLinkMapper;
    private final WikiLogMapper wikiLogMapper;

    public Result<Page<KnowledgeArticle>> getKnowledgeList(int page, int size, String keyword, String category, String position) {
        LambdaQueryWrapper<KnowledgeArticle> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(KnowledgeArticle::getStatus, "PUBLISHED");
        if (keyword != null && !keyword.isEmpty()) {
            wrapper.and(w -> w.like(KnowledgeArticle::getTitle, keyword).or().like(KnowledgeArticle::getContent, keyword));
        }
        if (category != null && !category.isEmpty()) {
            wrapper.eq(KnowledgeArticle::getCategory, category);
        }
        if (position != null && !position.isEmpty()) {
            wrapper.eq(KnowledgeArticle::getPosition, position);
        }
        wrapper.orderByDesc(KnowledgeArticle::getUpdateTime);
        Page<KnowledgeArticle> result = knowledgeArticleMapper.selectPage(new Page<>(page, size), wrapper);
        return Result.success(result);
    }

    public Result<Page<KnowledgeArticle>> getMyKnowledge(Long userId, int page, int size) {
        LambdaQueryWrapper<KnowledgeArticle> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(KnowledgeArticle::getAuthorId, userId).orderByDesc(KnowledgeArticle::getUpdateTime);
        Page<KnowledgeArticle> result = knowledgeArticleMapper.selectPage(new Page<>(page, size), wrapper);
        return Result.success(result);
    }

    @Transactional
    public Result<KnowledgeArticle> createKnowledge(KnowledgeArticle article, Long userId) {
        article.setAuthorId(userId);
        article.setStatus("PUBLISHED");
        article.setVersion(1);
        article.setViewCount(0);
        article.setLikeCount(0);
        knowledgeArticleMapper.insert(article);
        log.info("知识条目创建: id={}, title={}", article.getId(), article.getTitle());
        wikiCompilerService.ingest(article.getId());
        return Result.success(article);
    }

    @Transactional
    public Result<KnowledgeArticle> updateKnowledge(KnowledgeArticle article, Long userId) {
        KnowledgeArticle existing = knowledgeArticleMapper.selectById(article.getId());
        if (existing == null) {
            return Result.error("知识条目不存在");
        }
        if (!userId.equals(existing.getAuthorId())) {
            return Result.forbidden("无权修改他人的知识条目");
        }
        existing.setTitle(article.getTitle());
        existing.setContent(article.getContent());
        existing.setTags(article.getTags());
        existing.setCategory(article.getCategory());
        existing.setPosition(article.getPosition());
        existing.setDifficulty(article.getDifficulty());
        existing.setVersion(existing.getVersion() + 1);
        knowledgeArticleMapper.updateById(existing);
        log.info("知识条目更新: id={}, version={}", existing.getId(), existing.getVersion());
        wikiCompilerService.ingest(existing.getId());
        return Result.success(existing);
    }

    public Result<KnowledgeArticle> getKnowledgeDetail(Long id) {
        KnowledgeArticle article = knowledgeArticleMapper.selectById(id);
        if (article == null) {
            return Result.error("知识条目不存在");
        }
        article.setViewCount(article.getViewCount() + 1);
        knowledgeArticleMapper.updateById(article);
        return Result.success(article);
    }

    @Transactional
    public Result<String> deleteKnowledge(Long id, Long userId) {
        KnowledgeArticle article = knowledgeArticleMapper.selectById(id);
        if (article == null) {
            return Result.error("知识条目不存在");
        }
        if (!userId.equals(article.getAuthorId())) {
            return Result.forbidden("无权删除他人的知识条目");
        }
        knowledgeArticleMapper.deleteById(id);
        log.info("知识条目删除: id={}", id);
        return Result.success("删除成功");
    }

    @Transactional
    public Result<String> likeKnowledge(Long id) {
        KnowledgeArticle article = knowledgeArticleMapper.selectById(id);
        if (article == null) {
            return Result.error("知识条目不存在");
        }
        article.setLikeCount(article.getLikeCount() + 1);
        knowledgeArticleMapper.updateById(article);
        return Result.success("点赞成功");
    }

    public Result<Map<String, Object>> getWikiStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalPages", wikiPageMapper.selectCount(null));
        stats.put("totalLinks", wikiLinkMapper.selectCount(null));
        stats.put("totalLogs", wikiLogMapper.selectCount(null));
        Map<String, Long> pageTypeCounts = new HashMap<>();
        for (String type : List.of("CONCEPT", "QUESTION", "SUMMARY", "INDEX")) {
            pageTypeCounts.put(type, wikiPageMapper.selectCount(
                new LambdaQueryWrapper<WikiPage>().eq(WikiPage::getPageType, type)));
        }
        stats.put("pageTypeCounts", pageTypeCounts);
        return Result.success(stats);
    }

    public Result<Page<WikiLog>> getWikiLogs(int page, int size) {
        Page<WikiLog> result = wikiLogMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<WikiLog>().orderByDesc(WikiLog::getCreateTime));
        return Result.success(result);
    }

    public Result<String> rebuildWiki() {
        String msg = wikiCompilerService.rebuildAll();
        return Result.success(msg);
    }

    public Result<Map<String, Object>> getKnowledgeStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalArticles", knowledgeArticleMapper.selectCount(new LambdaQueryWrapper<>()));
        LambdaQueryWrapper<KnowledgeArticle> pubWrapper = new LambdaQueryWrapper<>();
        pubWrapper.eq(KnowledgeArticle::getStatus, "PUBLISHED");
        stats.put("publishedArticles", knowledgeArticleMapper.selectCount(pubWrapper));
        return Result.success(stats);
    }
}
