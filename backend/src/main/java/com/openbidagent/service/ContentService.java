package com.openbidagent.service;

import com.openbidagent.ai.AiChatService;
import com.openbidagent.ai.prompts.ContentPrompts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

/**
 * 正文生成服务。
 */
@Slf4j
@Service
public class ContentService {

    private final AiChatService aiChatService;

    public ContentService(AiChatService aiChatService) {
        this.aiChatService = aiChatService;
    }

    /**
     * 流式生成单章节内容，通过 SseEmitter 返回。
     */
    public void streamChapterContent(
            SseEmitter emitter,
            Map<String, Object> chapter,
            List<Map<String, Object>> parentChapters,
            List<Map<String, Object>> siblingChapters,
            String projectOverview) {

        List<Map<String, String>> messages = ContentPrompts.buildChapterContentMessages(
                chapter, parentChapters, siblingChapters, projectOverview);
        aiChatService.streamToEmitter(emitter, messages, 0.7);
    }

    /**
     * 生成单章节完整正文（非流式）。
     */
    public String generateChapterContent(
            Map<String, Object> chapter,
            List<Map<String, Object>> parentChapters,
            List<Map<String, Object>> siblingChapters,
            String projectOverview) {

        List<Map<String, String>> messages = ContentPrompts.buildChapterContentMessages(
                chapter, parentChapters, siblingChapters, projectOverview);
        return aiChatService.collectChat(messages, 0.7);
    }
}
