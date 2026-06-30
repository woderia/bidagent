package com.openbidagent.controller;

import com.openbidagent.exception.AppException;
import com.openbidagent.model.dto.ChapterContentRequest;
import com.openbidagent.service.ContentService;
import com.openbidagent.sse.SseHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

/**
 * 内容管理 API。
 */
@Slf4j
@RestController
@RequestMapping("/api/content")
public class ContentController {

    private final ContentService contentService;

    public ContentController(ContentService contentService) {
        this.contentService = contentService;
    }

    /**
     * 为单个章节生成完整内容（非流式）。
     */
    @PostMapping("/generate-chapter")
    public Map<String, Object> generateChapterContent(@RequestBody ChapterContentRequest request) {
        try {
            String content = contentService.generateChapterContent(
                    request.getChapter(),
                    request.getParentChapters(),
                    request.getSiblingChapters(),
                    request.getProjectOverview()
            );
            return Map.of("success", true, "content", content);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("章节内容生成失败", e);
            throw new AppException("章节内容生成失败: " + e.getMessage());
        }
    }

    /**
     * 流式生成单章节内容。
     */
    @PostMapping("/generate-chapter-stream")
    public SseEmitter generateChapterContentStream(@RequestBody ChapterContentRequest request) {
        SseEmitter emitter = new SseEmitter(300000L); // 5 minutes timeout

        emitter.onCompletion(() -> log.debug("章节内容流完成"));
        emitter.onTimeout(() -> log.warn("章节内容流超时"));
        emitter.onError(e -> log.error("章节内容流错误: {}", e.getMessage()));

        new Thread(() -> {
            try {
                contentService.streamChapterContent(
                        emitter,
                        request.getChapter(),
                        request.getParentChapters(),
                        request.getSiblingChapters(),
                        request.getProjectOverview()
                );
            } catch (AppException e) {
                SseHelper.safeSendError(emitter, e.getMessage());
                SseHelper.safeSendDone(emitter);
            } catch (Exception e) {
                log.error("章节内容流式生成失败", e);
                SseHelper.safeSendError(emitter, "章节内容生成失败，请稍后重试");
                SseHelper.safeSendDone(emitter);
            }
        }).start();

        return emitter;
    }
}
