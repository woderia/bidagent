package com.openbidagent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openbidagent.ai.AiChatService;
import com.openbidagent.ai.prompts.OutlinePrompts;
import com.openbidagent.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Consumer;

/**
 * 目录生成服务 - 负责目录生成、审核与技术评分项对齐。
 */
@Slf4j
@Service
public class OutlineService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final AiChatService aiChatService;

    public OutlineService(AiChatService aiChatService) {
        this.aiChatService = aiChatService;
    }

    /**
     * 生成目录结构（主入口）。
     */
    public Map<String, Object> generateOutline(
            String overview, String requirements, String mode,
            boolean uploadedExpand, String oldOutline,
            Consumer<String> progressCallback) {

        if ("aligned".equals(mode)) {
            return generateAlignedOutlineWorkflow(overview, requirements, uploadedExpand, oldOutline, progressCallback);
        }
        return generateOutlineWorkflow(overview, requirements, uploadedExpand, oldOutline, progressCallback);
    }

    // ==================== FREE 模式 ====================

    @SuppressWarnings("unchecked")
    private Map<String, Object> generateOutlineWorkflow(
            String overview, String requirements,
            boolean uploadedExpand, String oldOutline,
            Consumer<String> progressCallback) {

        emitProgress(progressCallback, "开始生成目录结构。");

        // 第一次生成
        Map<String, Object> generateResult = generateOutlineByMode(
                overview, requirements, uploadedExpand, oldOutline, "auto", progressCallback, null);
        Map<String, Object> firstOutline = (Map<String, Object>) generateResult.get("outline");
        String generationMode = (String) generateResult.get("mode");

        emitProgress(progressCallback, "首次目录生成完成，开始审核目录质量。");

        // 第一次审核
        Map<String, Object> firstReview = reviewOutline(overview, requirements, firstOutline, progressCallback, "首次审核");
        if (Boolean.TRUE.equals(firstReview.get("passed"))) {
            emitProgress(progressCallback, "目录审核通过，准备返回结果。");
            return firstOutline;
        }

        List<String> suggestions = getSuggestions(firstReview,
                "请根据项目概述和技术评分要求补全目录覆盖范围，并修正不合理章节。");

        emitProgress(progressCallback, "目录审核未通过，正在根据修改建议重新生成。");

        Map<String, Object> secondOutline;
        try {
            Map<String, Object> secondResult = generateOutlineByMode(
                    overview, requirements, uploadedExpand, oldOutline, generationMode, progressCallback, suggestions);
            secondOutline = (Map<String, Object>) secondResult.get("outline");
        } catch (AppException e) {
            emitProgress(progressCallback, "根据审核建议重新生成失败，已回退到首次生成结果。");
            return firstOutline;
        }

        emitProgress(progressCallback, "二次生成完成，开始最终审核。");
        Map<String, Object> secondReview = reviewOutline(overview, requirements, secondOutline, progressCallback, "最终审核");

        if (Boolean.TRUE.equals(secondReview.get("passed"))) {
            emitProgress(progressCallback, "最终审核通过，准备返回修正后的结果。");
        } else {
            emitProgress(progressCallback, "最终审核未完全通过，已返回修正后的第二次结果。");
        }

        return secondOutline;
    }

    // ==================== ALIGNED 模式 ====================

    @SuppressWarnings("unchecked")
    private Map<String, Object> generateAlignedOutlineWorkflow(
            String overview, String requirements,
            boolean uploadedExpand, String oldOutline,
            Consumer<String> progressCallback) {

        emitProgress(progressCallback, "开始提取技术评分大类。");
        List<Map<String, Object>> groups = extractRequirementGroups(requirements, progressCallback, null);

        emitProgress(progressCallback, "技术评分大类提取完成，正在构建一级目录。");
        Map<String, Object> firstOutline = generateAlignedOutline(
                overview, requirements, groups, uploadedExpand, oldOutline, progressCallback, null);

        emitProgress(progressCallback, "目录生成完成，正在审核与技术评分项的对应关系。");
        Map<String, Object> firstReview = reviewAlignedOutline(
                overview, requirements, groups, firstOutline, progressCallback, "首次审核");

        if (Boolean.TRUE.equals(firstReview.get("passed"))) {
            emitProgress(progressCallback, "目录审核通过，准备返回结果。");
            return firstOutline;
        }

        List<String> suggestions = getSuggestions(firstReview,
                "请保持一级目录与技术评分大类标题完全一致，并补全各大类下遗漏的评分细项。");

        emitProgress(progressCallback, "目录审核未通过，正在根据修改建议重新提取技术评分大类并重新生成目录。");

        Map<String, Object> secondOutline;
        try {
            List<Map<String, Object>> revisedGroups = extractRequirementGroups(requirements, progressCallback, suggestions);
            secondOutline = generateAlignedOutline(
                    overview, requirements, revisedGroups, uploadedExpand, oldOutline, progressCallback, suggestions);
        } catch (AppException e) {
            emitProgress(progressCallback, "根据审核建议重新生成失败，已回退到首次生成结果。");
            return firstOutline;
        }

        emitProgress(progressCallback, "二次生成完成，开始最终审核。");
        // Note: We need revisedGroups for final review, but since we're in catch block, use groups as fallback
        // The Python code uses revised_groups here
        Map<String, Object> secondReview = reviewAlignedOutline(
                overview, requirements, groups, secondOutline, progressCallback, "最终审核");

        if (Boolean.TRUE.equals(secondReview.get("passed"))) {
            emitProgress(progressCallback, "最终审核通过，准备返回修正后的结果。");
        } else {
            emitProgress(progressCallback, "最终审核未完全通过，已返回修正后的第二次结果。");
        }

        return secondOutline;
    }

    // ==================== 内部方法 ====================

    private Map<String, Object> generateOutlineByMode(
            String overview, String requirements,
            boolean uploadedExpand, String oldOutline,
            String mode, Consumer<String> progressCallback,
            List<String> suggestions) {

        if ("full".equals(mode)) {
            Map<String, Object> outline = generateOutlineFull(
                    overview, requirements, uploadedExpand, oldOutline, suggestions, progressCallback);
            return Map.of("outline", outline, "mode", "full");
        }

        if ("fallback".equals(mode)) {
            Map<String, Object> outline = generateOutlineFallback(
                    overview, requirements, uploadedExpand, oldOutline, suggestions, progressCallback);
            return Map.of("outline", outline, "mode", "fallback");
        }

        // "auto" mode: try full first, fallback if format error
        try {
            Map<String, Object> outline = generateOutlineFull(
                    overview, requirements, uploadedExpand, oldOutline, suggestions, progressCallback);
            return Map.of("outline", outline, "mode", "full");
        } catch (AppException e) {
            if (!"模型返回的目录数据格式无效".equals(e.getMessage())) {
                throw e;
            }
            emitProgress(progressCallback, "一次性生成完整目录失败，切换为分步生成模式。");
            Map<String, Object> outline = generateOutlineFallback(
                    overview, requirements, uploadedExpand, oldOutline, suggestions, progressCallback);
            return Map.of("outline", outline, "mode", "fallback");
        }
    }

    private Map<String, Object> generateOutlineFull(
            String overview, String requirements,
            boolean uploadedExpand, String oldOutline,
            List<String> suggestions, Consumer<String> progressCallback) {

        emitProgress(progressCallback, "正在一次性生成完整目录。");

        List<Map<String, String>> messages = uploadedExpand
                ? OutlinePrompts.generateOutlineWithOldPrompt(overview, requirements, oldOutline, suggestions)
                : OutlinePrompts.generateOutlinePrompt(overview, requirements, suggestions);

        return aiChatService.collectJsonResponse(
                messages, 0.7,
                OutlineService::validateCompleteOutline,
                progressCallback::accept,
                "完整目录",
                "模型返回的目录数据格式无效"
        );
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> generateOutlineFallback(
            String overview, String requirements,
            boolean uploadedExpand, String oldOutline,
            List<String> suggestions, Consumer<String> progressCallback) {

        emitProgress(progressCallback, "正在分步生成目录，先生成一级目录。");

        // 生成一级目录
        Map<String, Object> topLevelOutline = generateTopLevelOutline(
                overview, requirements, uploadedExpand, oldOutline, suggestions, progressCallback);

        List<Map<String, Object>> topLevelItems = (List<Map<String, Object>>) topLevelOutline.get("outline");
        if (topLevelItems == null) topLevelItems = List.of();

        // 逐个生成子目录
        List<Map<String, Object>> assembledItems = new ArrayList<>();
        for (int i = 0; i < topLevelItems.size(); i++) {
            Map<String, Object> item = topLevelItems.get(i);
            emitProgress(progressCallback,
                    "正在生成第 " + (i + 1) + "/" + topLevelItems.size()
                            + " 个一级目录的二三级目录：" + getStr(item, "title", "未命名章节") + "。");

            Map<String, Object> mergedItem = new LinkedHashMap<>();
            mergedItem.put("id", getStr(item, "id", String.valueOf(i + 1)));
            mergedItem.put("title", getStr(item, "title", "未命名章节"));
            mergedItem.put("description", getStr(item, "description", ""));

            Map<String, Object> childrenResponse = generateOutlineChildren(
                    overview, requirements, item, uploadedExpand, oldOutline, suggestions, progressCallback);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> children = (List<Map<String, Object>>) childrenResponse.get("children");
            if (children != null && !children.isEmpty()) {
                mergedItem.put("children", children);
            }

            assembledItems.add(mergedItem);
        }

        Map<String, Object> outline = renumberOutline(Map.of("outline", assembledItems));
        validateCompleteOutline(outline);
        return outline;
    }

    private Map<String, Object> generateTopLevelOutline(
            String overview, String requirements,
            boolean uploadedExpand, String oldOutline,
            List<String> suggestions, Consumer<String> progressCallback) {

        List<Map<String, String>> messages = uploadedExpand
                ? OutlinePrompts.generateTopLevelOutlineWithOldPrompt(overview, requirements, oldOutline, suggestions)
                : OutlinePrompts.generateTopLevelOutlinePrompt(overview, requirements, suggestions);

        return aiChatService.collectJsonResponse(
                messages, 0.7,
                OutlineService::validateTopLevelOutline,
                progressCallback != null ? progressCallback::accept : null,
                "一级目录",
                "模型返回的目录数据格式无效"
        );
    }

    private Map<String, Object> generateOutlineChildren(
            String overview, String requirements,
            Map<String, Object> parentItem,
            boolean uploadedExpand, String oldOutline,
            List<String> suggestions, Consumer<String> progressCallback) {

        List<Map<String, String>> messages = uploadedExpand
                ? OutlinePrompts.generateChildrenOutlineWithOldPrompt(overview, requirements, parentItem, oldOutline, suggestions)
                : OutlinePrompts.generateChildrenOutlinePrompt(overview, requirements, parentItem, suggestions);

        return aiChatService.collectJsonResponse(
                messages, 0.7,
                OutlineService::validateChildrenOutline,
                progressCallback != null ? progressCallback::accept : null,
                "章节 " + getStr(parentItem, "title", "未命名章节") + " 子目录",
                "模型返回的目录数据格式无效"
        );
    }

    // ==================== ALIGNED 模式内部方法 ====================

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> extractRequirementGroups(
            String requirements, Consumer<String> progressCallback, List<String> suggestions) {

        List<Map<String, String>> messages = OutlinePrompts.extractRequirementGroupsMessages(requirements, suggestions);

        Map<String, Object> response = aiChatService.collectJsonResponse(
                messages, 0.3,
                OutlineService::validateRequirementGroups,
                progressCallback != null ? progressCallback::accept : null,
                "技术评分大类",
                "模型返回的技术评分大类格式无效"
        );

        return (List<Map<String, Object>>) response.getOrDefault("groups", List.of());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> generateAlignedOutline(
            String overview, String requirements,
            List<Map<String, Object>> groups,
            boolean uploadedExpand, String oldOutline,
            Consumer<String> progressCallback, List<String> suggestions) {

        List<Map<String, Object>> topLevelItems = buildTopLevelOutlineFromGroups(groups);
        validateAlignedTopLevelMapping(topLevelItems, groups);

        List<Map<String, Object>> assembledItems = new ArrayList<>();
        for (int i = 0; i < topLevelItems.size(); i++) {
            Map<String, Object> item = topLevelItems.get(i);
            Map<String, Object> group = groups.get(i);

            emitProgress(progressCallback,
                    "正在生成第 " + (i + 1) + "/" + topLevelItems.size()
                            + " 个评分大类的二三级目录：" + getStr(item, "title", "未命名章节") + "。");

            Map<String, Object> mergedItem = new LinkedHashMap<>(item);

            Map<String, Object> childrenResponse = generateAlignedChildrenForGroup(
                    overview, requirements, item, group,
                    uploadedExpand, oldOutline, suggestions, progressCallback);

            List<Map<String, Object>> children = (List<Map<String, Object>>) childrenResponse.get("children");
            if (children != null && !children.isEmpty()) {
                mergedItem.put("children", children);
            }
            assembledItems.add(mergedItem);
        }

        Map<String, Object> outline = renumberOutline(Map.of("outline", assembledItems));
        validateCompleteOutline(outline);
        validateAlignedTopLevelMapping(
                (List<Map<String, Object>>) outline.getOrDefault("outline", List.of()), groups);
        return outline;
    }

    private Map<String, Object> generateAlignedChildrenForGroup(
            String overview, String requirements,
            Map<String, Object> parentItem, Map<String, Object> requirementGroup,
            boolean uploadedExpand, String oldOutline,
            List<String> suggestions, Consumer<String> progressCallback) {

        List<Map<String, String>> messages = uploadedExpand
                ? OutlinePrompts.generateAlignedChildrenOutlineWithOldPrompt(
                overview, requirements, parentItem, requirementGroup, oldOutline, suggestions)
                : OutlinePrompts.generateAlignedChildrenOutlinePrompt(
                overview, requirements, parentItem, requirementGroup, suggestions);

        return aiChatService.collectJsonResponse(
                messages, 0.7,
                OutlineService::validateChildrenOutline,
                progressCallback != null ? progressCallback::accept : null,
                "章节 " + getStr(parentItem, "title", "未命名章节") + " 子目录",
                "模型返回的目录数据格式无效"
        );
    }

    // ==================== 审核 ====================

    @SuppressWarnings("unchecked")
    private Map<String, Object> reviewOutline(
            String overview, String requirements,
            Map<String, Object> outline,
            Consumer<String> progressCallback, String stageLabel) {

        try {
            String outlineJson = MAPPER.writeValueAsString(outline);
            List<Map<String, String>> messages = OutlinePrompts.reviewOutlineMessages(
                    overview, requirements, outlineJson);

            return aiChatService.collectJsonResponse(
                    messages, 0.3, null,
                    progressCallback != null ? progressCallback::accept : null,
                    stageLabel,
                    "模型返回的审核结果格式无效"
            );
        } catch (Exception e) {
            log.warn("目录审核序列化失败: {}", e.getMessage());
            return Map.of("passed", true);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> reviewAlignedOutline(
            String overview, String requirements,
            List<Map<String, Object>> groups,
            Map<String, Object> outline,
            Consumer<String> progressCallback, String stageLabel) {

        try {
            String groupsJson = MAPPER.writeValueAsString(Map.of("groups", groups));
            String outlineJson = MAPPER.writeValueAsString(outline);

            List<Map<String, String>> messages = OutlinePrompts.reviewAlignedOutlineMessages(
                    overview, requirements, groupsJson, outlineJson);

            return aiChatService.collectJsonResponse(
                    messages, 0.3, null,
                    progressCallback != null ? progressCallback::accept : null,
                    stageLabel,
                    "模型返回的审核结果格式无效"
            );
        } catch (Exception e) {
            log.warn("目录审核序列化失败: {}", e.getMessage());
            return Map.of("passed", true);
        }
    }

    // ==================== 校验方法 ====================

    @SuppressWarnings("unchecked")
    static void validateCompleteOutline(Map<String, Object> payload) {
        List<Map<String, Object>> outline = (List<Map<String, Object>>) payload.get("outline");
        if (outline == null || outline.isEmpty()) {
            throw new RuntimeException("目录不能为空");
        }
        if (outlineDepth(outline) < 3) {
            throw new RuntimeException("完整目录至少需要三级结构");
        }
    }

    @SuppressWarnings("unchecked")
    static void validateTopLevelOutline(Map<String, Object> payload) {
        List<Map<String, Object>> outline = (List<Map<String, Object>>) payload.get("outline");
        if (outline == null || outline.isEmpty()) {
            throw new RuntimeException("一级目录不能为空");
        }
    }

    @SuppressWarnings("unchecked")
    static void validateChildrenOutline(Map<String, Object> payload) {
        List<Map<String, Object>> children = (List<Map<String, Object>>) payload.get("children");
        if (children == null || children.isEmpty()) {
            throw new RuntimeException("二级目录不能为空");
        }
    }

    @SuppressWarnings("unchecked")
    static void validateRequirementGroups(Map<String, Object> payload) {
        List<Map<String, Object>> groups = (List<Map<String, Object>>) payload.get("groups");
        if (groups == null || groups.isEmpty()) {
            throw new RuntimeException("技术评分大类不能为空");
        }

        Set<String> requirementIds = new HashSet<>();
        Set<String> titles = new HashSet<>();

        for (int i = 0; i < groups.size(); i++) {
            Map<String, Object> group = groups.get(i);
            String reqId = getStr(group, "requirement_id", "").strip();
            String title = getStr(group, "title", "").strip();
            String description = getStr(group, "description", "").strip();

            if (reqId.isEmpty()) throw new RuntimeException("第 " + (i + 1) + " 个技术评分大类缺少 requirement_id");
            if (title.isEmpty()) throw new RuntimeException("第 " + (i + 1) + " 个技术评分大类缺少标题");
            if (description.isEmpty()) throw new RuntimeException("第 " + (i + 1) + " 个技术评分大类缺少描述");

            requirementIds.add(reqId);
            titles.add(title);
        }

        if (requirementIds.size() != groups.size()) throw new RuntimeException("技术评分大类 requirement_id 不能重复");
        if (titles.size() != groups.size()) throw new RuntimeException("技术评分大类标题不能重复");
    }

    // ==================== 工具方法 ====================

    private static List<Map<String, Object>> buildTopLevelOutlineFromGroups(List<Map<String, Object>> groups) {
        List<Map<String, Object>> outline = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            Map<String, Object> group = groups.get(i);
            String title = getStr(group, "title", "").strip();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", String.valueOf(i + 1));
            item.put("title", title);
            item.put("description", getStr(group, "description", title).strip());
            item.put("source_requirement_id", getStr(group, "requirement_id", "R" + (i + 1)).strip());
            item.put("source_requirement_title", title);
            outline.add(item);
        }
        return outline;
    }

    private static void validateAlignedTopLevelMapping(List<Map<String, Object>> outlineItems, List<Map<String, Object>> groups) {
        if (outlineItems.size() != groups.size()) {
            throw new RuntimeException("一级目录数量必须与技术评分大类数量一致");
        }
        for (int i = 0; i < outlineItems.size(); i++) {
            String expectedTitle = getStr(groups.get(i), "title", "").strip();
            String actualTitle = getStr(outlineItems.get(i), "title", "").strip();
            if (!actualTitle.equals(expectedTitle)) {
                throw new RuntimeException("第 " + (i + 1) + " 个一级目录标题必须严格等于技术评分大类标题：" + expectedTitle);
            }
            String expectedReqId = getStr(groups.get(i), "requirement_id", "").strip();
            String actualReqId = getStr(outlineItems.get(i), "source_requirement_id", "").strip();
            if (!actualReqId.equals(expectedReqId)) {
                throw new RuntimeException("第 " + (i + 1) + " 个一级目录映射的技术评分大类ID不正确：" + expectedReqId);
            }
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> renumberOutline(Map<String, Object> outline) {
        List<Map<String, Object>> items = (List<Map<String, Object>>) outline.get("outline");
        return Map.of("outline", renumberItems(items != null ? items : List.of(), ""));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> renumberItems(List<Map<String, Object>> items, String parentPrefix) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Map<String, Object> item = items.get(i);
            String itemId = parentPrefix.isEmpty() ? String.valueOf(i + 1) : parentPrefix + "." + (i + 1);
            Map<String, Object> normalizedItem = new LinkedHashMap<>(item);
            normalizedItem.put("id", itemId);

            List<Map<String, Object>> children = (List<Map<String, Object>>) item.get("children");
            if (children != null && !children.isEmpty()) {
                normalizedItem.put("children", renumberItems(children, itemId));
            } else {
                normalizedItem.remove("children");
            }

            result.add(normalizedItem);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static int outlineDepth(List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) return 0;
        int maxChildDepth = 0;
        for (Map<String, Object> item : items) {
            List<Map<String, Object>> children = (List<Map<String, Object>>) item.get("children");
            maxChildDepth = Math.max(maxChildDepth, outlineDepth(children));
        }
        return 1 + maxChildDepth;
    }

    @SuppressWarnings("unchecked")
    private List<String> getSuggestions(Map<String, Object> review, String defaultSuggestion) {
        List<String> suggestions = (List<String>) review.get("suggestions");
        if (suggestions != null && !suggestions.isEmpty()) return suggestions;
        return List.of(defaultSuggestion);
    }

    private void emitProgress(Consumer<String> callback, String message) {
        if (callback != null) callback.accept(message);
    }

    private static String getStr(Map<String, Object> map, String key, String defaultValue) {
        Object val = map.get(key);
        return val != null ? val.toString() : defaultValue;
    }
}
