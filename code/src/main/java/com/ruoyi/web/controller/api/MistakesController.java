package com.ruoyi.web.controller.api;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.framework.security.SecurityUtils;
import com.ruoyi.system.domain.Question;
import com.ruoyi.system.domain.UserRecord;
import com.ruoyi.system.mapper.QuestionMapper;
import com.ruoyi.system.mapper.UserRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * P0-3: C端错题本接口
 * 前端 mistakes.js 调用 GET /api/mistakes/list
 * design.md §2.7: 错题本是"题库浏览器"的子集, 筛选 is_correct=false 且未掌握的记录
 */
@RestController
@RequestMapping("/api/mistakes")
@RequiredArgsConstructor
public class MistakesController {

    private final UserRecordMapper userRecordMapper;
    private final QuestionMapper questionMapper;

    /**
     * 错题列表
     * 返回用户在指定科目下做错过(lapses>0)且未掌握的题目列表
     *
     * @param subjectId 科目ID
     * @param page      页码 (从1开始)
     * @param pageSize  每页数量
     */
    @GetMapping("/list")
    public AjaxResult list(@RequestParam(required = false) Long subjectId,
                           @RequestParam(required = false) Long courseId,
                           @RequestParam(required = false) Long targetUserId,
                           @RequestParam(defaultValue = "1") int page,
                           @RequestParam(defaultValue = "20") int pageSize) {
        Long userId = targetUserId != null ? targetUserId : SecurityUtils.getUserId();
        // 前端 mistakes.js 传 courseId, 后端统一映射为 subjectId
        Long effectiveSubjectId = subjectId != null ? subjectId : courseId;
        if (effectiveSubjectId == null) {
            return AjaxResult.error(400, "courseId 或 subjectId 不能为空");
        }

        // 查询高错题ID (lapses >= 1, 即至少错过一次)
        List<Long> mistakeIds = userRecordMapper.selectHardQuestionIds(userId, effectiveSubjectId, 1, 1000);

        if (mistakeIds.isEmpty()) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("list", Collections.emptyList());
            empty.put("total", 0);
            empty.put("page", page);
            empty.put("pageSize", pageSize);
            return AjaxResult.success(empty);
        }

        // 内存分页 (V1 适用于万题级别)
        int total = mistakeIds.size();
        int offset = (page - 1) * pageSize;
        int fromIdx = Math.min(offset, total);
        int toIdx = Math.min(offset + pageSize, total);
        List<Long> pageIds = mistakeIds.subList(fromIdx, toIdx);

        Map<String, Object> result = new HashMap<>();
        if (pageIds.isEmpty()) {
            result.put("list", Collections.emptyList());
        } else {
            List<Question> questions = questionMapper.selectQuestionsByIds(pageIds);
            // 附带 lapses 信息
            List<UserRecord> records = userRecordMapper.selectByUserAndQuestionIds(userId, pageIds);
            Map<Long, UserRecord> recordMap = records.stream()
                    .collect(Collectors.toMap(UserRecord::getQuestionId, r -> r, (a, b) -> a));

            List<Map<String, Object>> listData = new ArrayList<>();
            for (Question q : questions) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", q.getId());
                item.put("content", q.getContent());
                item.put("options", q.getOptions());
                item.put("answer", q.getAnswer());
                item.put("analysis", q.getAnalysis());
                item.put("difficulty", q.getDifficulty());
                item.put("chapterId", q.getChapterId());
                item.put("chapter_id", q.getChapterId()); // 前端 mistakes.js 用下划线命名
                item.put("subjectId", q.getSubjectId());

                UserRecord rec = recordMap.get(q.getId());
                if (rec != null) {
                    item.put("lapses", rec.getLapses());
                    item.put("error_count", rec.getLapses()); // 前端 mistakes.js 用 error_count
                    item.put("lastAnswer", rec.getUserAnswer());
                    item.put("isMastered", rec.getIsMastered());
                    item.put("is_mastered", rec.getIsMastered()); // 前端 mistakes.js 用下划线命名
                    // 前端 mistakes.js 用 last_error_time 排序
                    item.put("last_error_time", rec.getUpdateTime() != null
                            ? rec.getUpdateTime().toString() : null);
                }
                listData.add(item);
            }
            result.put("list", listData);
        }
        result.put("total", total);
        result.put("page", page);
        result.put("pageSize", pageSize);
        return AjaxResult.success(result);
    }
}
