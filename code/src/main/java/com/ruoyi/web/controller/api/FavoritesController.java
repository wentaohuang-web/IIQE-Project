package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.Question;
import com.ruoyi.system.domain.UserFavorite;
import com.ruoyi.system.mapper.QuestionMapper;
import com.ruoyi.system.mapper.UserFavoriteMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * C端收藏接口
 * design.md §2.7: 收藏夹
 */
@RestController
@RequestMapping("/api/favorites")
@RequiredArgsConstructor
public class FavoritesController {

    private final UserFavoriteMapper userFavoriteMapper;
    private final QuestionMapper questionMapper;

    /**
     * 收藏/取消收藏 (Toggle)
     * design.md §2.7: POST /api/favorites/toggle
     * 前端 study.js: post('/api/favorites/toggle', { questionId, courseId }) — JSON body
     * 兼容 query param 和 JSON body 两种传参方式
     */
    @PostMapping("/toggle")
    public AjaxResult toggle(@RequestParam(required = false) Long questionId,
                             @RequestBody(required = false) Map<String, Object> body) {
        Long userId = SecurityUtils.getUserId();
        Long effectiveQuestionId = questionId;
        if (effectiveQuestionId == null && body != null && body.get("questionId") != null) {
            effectiveQuestionId = Long.valueOf(body.get("questionId").toString());
        }
        if (effectiveQuestionId == null) {
            return AjaxResult.error(400, "questionId 不能为空");
        }
        UserFavorite existing = userFavoriteMapper.selectByUserAndQuestion(userId, effectiveQuestionId);
        if (existing != null) {
            userFavoriteMapper.deleteFavorite(userId, effectiveQuestionId);
            return AjaxResult.success("已取消收藏");
        } else {
            userFavoriteMapper.insertFavorite(userId, effectiveQuestionId);
            return AjaxResult.success("已收藏");
        }
    }

    /**
     * 收藏列表 (含题目详情)
     * 前端 favorites.js 需要: id(题目ID), content, options, answer, analysis, chapter_id, favorite_time
     */
    @GetMapping("/list")
    public AjaxResult list(@RequestParam(required = false) Long subjectId,
                           @RequestParam(required = false) Long courseId,
                           @RequestParam(defaultValue = "1") int page,
                           @RequestParam(defaultValue = "50") int limit) {
        Long userId = SecurityUtils.getUserId();
        Long effectiveSubjectId = subjectId != null ? subjectId : courseId;
        List<UserFavorite> favorites = userFavoriteMapper.selectFavoriteList(userId, effectiveSubjectId);

        if (favorites.isEmpty()) {
            return AjaxResult.success(Collections.emptyList());
        }

        // 提取所有收藏的 questionId, 批量查询题目详情
        List<Long> questionIds = favorites.stream()
                .map(UserFavorite::getQuestionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        Map<Long, Question> questionMap = questionMapper.selectQuestionsByIds(questionIds).stream()
                .collect(Collectors.toMap(Question::getId, q -> q, (a, b) -> a));

        // 组装前端需要的结构 (含题目详情 + 收藏时间)
        List<Map<String, Object>> result = new ArrayList<>();
        for (UserFavorite fav : favorites) {
            Question q = questionMap.get(fav.getQuestionId());
            if (q == null) continue;

            Map<String, Object> item = new HashMap<>();
            item.put("id", q.getId());
            item.put("content", q.getContent());
            item.put("options", q.getOptions());
            item.put("answer", q.getAnswer());
            item.put("analysis", q.getAnalysis());
            item.put("difficulty", q.getDifficulty());
            item.put("chapter_id", q.getChapterId());
            item.put("chapterId", q.getChapterId());
            item.put("subjectId", q.getSubjectId());
            item.put("favorite_time", fav.getCreateTime());
            result.add(item);
        }

        return AjaxResult.success(result);
    }
}
