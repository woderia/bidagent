package com.openbidagent.controller;

import com.openbidagent.exception.AppException;
import com.openbidagent.model.dto.OutlineItem;
import com.openbidagent.model.dto.OutlineRequest;
import com.openbidagent.service.OutlineFileParserService;
import com.openbidagent.service.OutlineService;
import com.openbidagent.sse.SseHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * 目录管理 API。
 */
@Slf4j
@RestController
@RequestMapping("/api/outline")
public class OutlineController {

    private final OutlineService outlineService;
    private final OutlineFileParserService outlineFileParserService;

    public OutlineController(OutlineService outlineService,
                             OutlineFileParserService outlineFileParserService) {
        this.outlineService = outlineService;
        this.outlineFileParserService = outlineFileParserService;
    }

    /**
     * 生成完整目录结构（非流式）。
     */
    @PostMapping("/generate")
    public Map<String, Object> generateOutline(@RequestBody OutlineRequest request) {
        try {
            return outlineService.generateOutline(
                    request.getOverview(),
                    request.getRequirements(),
                    request.getMode(),
                    Boolean.TRUE.equals(request.getUploadedExpand()),
                    request.getOldOutline(),
                    null // no progress callback for non-streaming
            );
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("目录生成失败", e);
            throw new AppException("目录生成失败: " + e.getMessage());
        }
    }

    /**
     * 流式生成目录结构。
     */
    @PostMapping("/generate-stream")
    public SseEmitter generateOutlineStream(@RequestBody OutlineRequest request) {
        SseEmitter emitter = new SseEmitter(600000L); // 10 minutes timeout

        // Queue for progress messages
        LinkedBlockingQueue<String> progressQueue = new LinkedBlockingQueue<>();

        emitter.onCompletion(() -> log.debug("目录生成流完成"));
        emitter.onTimeout(() -> log.warn("目录生成流超时"));
        emitter.onError(e -> log.error("目录生成流错误: {}", e.getMessage()));

        new Thread(() -> {
            try {
                // Progress callback puts messages into queue
                Map<String, Object> outline = outlineService.generateOutline(
                        request.getOverview(),
                        request.getRequirements(),
                        request.getMode(),
                        Boolean.TRUE.equals(request.getUploadedExpand()),
                        request.getOldOutline(),
                        message -> {
                            SseHelper.safeSendProgress(emitter, message);
                        }
                );

                // Send result
                SseHelper.safeSendResult(emitter, Map.of("outline", outline));

            } catch (AppException e) {
                SseHelper.safeSendError(emitter, e.getMessage());
            } catch (Exception e) {
                log.error("目录流式生成失败", e);
                SseHelper.safeSendError(emitter, "目录生成失败，请稍后重试");
            } finally {
                SseHelper.safeSendDone(emitter);
            }
        }).start();

        return emitter;
    }

    /**
     * 上传已写好的目录文件（.docx 或 .md），直接解析为目录树。
     */
    @PostMapping("/upload")
    public Map<String, Object> uploadOutline(@RequestParam("file") MultipartFile file) {
        try {
            String filename = file.getOriginalFilename();
            if (filename == null || (!filename.toLowerCase().endsWith(".docx")
                    && !filename.toLowerCase().endsWith(".md"))) {
                return Map.of(
                        "success", false,
                        "message", "不支持的文件类型，仅支持 .docx 和 .md"
                );
            }

            List<OutlineItem> outline = outlineFileParserService.parseOutlineFile(file);

            return Map.of(
                    "success", true,
                    "message", "目录文件解析成功",
                    "outline", outline
            );
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("目录文件上传失败", e);
            return Map.of(
                    "success", false,
                    "message", "目录文件解析失败: " + e.getMessage()
            );
        }
    }
}
