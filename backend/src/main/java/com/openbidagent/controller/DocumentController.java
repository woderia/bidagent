package com.openbidagent.controller;

import com.openbidagent.exception.AppException;
import com.openbidagent.model.dto.AnalysisRequest;
import com.openbidagent.model.dto.FileUploadResponse;
import com.openbidagent.model.dto.WordExportRequest;
import com.openbidagent.service.AnalysisService;
import com.openbidagent.service.FileService;
import com.openbidagent.service.TemplateService;
import com.openbidagent.service.WordExportService;
import com.openbidagent.sse.SseHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 文档处理 API。
 */
@Slf4j
@RestController
@RequestMapping("/api/document")
public class DocumentController {

    private final FileService fileService;
    private final AnalysisService analysisService;
    private final WordExportService wordExportService;
    private final TemplateService templateService;

    public DocumentController(FileService fileService, AnalysisService analysisService,
                              WordExportService wordExportService, TemplateService templateService) {
        this.fileService = fileService;
        this.analysisService = analysisService;
        this.wordExportService = wordExportService;
        this.templateService = templateService;
    }

    /**
     * 上传文档文件并提取文本内容。
     */
    @PostMapping("/upload")
    public FileUploadResponse uploadFile(@RequestParam("file") MultipartFile file) {
        try {
            if (!FileService.isSupportedDocument(file.getContentType())) {
                return new FileUploadResponse(false, "不支持的文件类型，请上传PDF或Word文档", null, null);
            }

            String fileContent = fileService.processUploadedFile(file);
            return new FileUploadResponse(true, "文件 " + file.getOriginalFilename() + " 上传成功", fileContent, null);

        } catch (Exception e) {
            log.error("文件上传失败", e);
            return new FileUploadResponse(false, "文件处理失败: " + e.getMessage(), null, null);
        }
    }

    /**
     * 流式分析文档内容。
     */
    @PostMapping("/analyze-stream")
    public SseEmitter analyzeDocumentStream(@RequestBody AnalysisRequest request) {
        SseEmitter emitter = new SseEmitter(300000L); // 5 minutes timeout

        // Set SSE headers via emitter
        emitter.onCompletion(() -> log.debug("分析流完成"));
        emitter.onTimeout(() -> log.warn("分析流超时"));
        emitter.onError(e -> log.error("分析流错误: {}", e.getMessage()));

        // Run analysis in separate thread
        new Thread(() -> {
            try {
                analysisService.streamDocumentAnalysis(emitter, request.getFileContent(), request.getAnalysisType());
            } catch (AppException e) {
                SseHelper.safeSendError(emitter, e.getMessage());
                SseHelper.safeSendDone(emitter);
            } catch (Exception e) {
                log.error("文档分析失败", e);
                SseHelper.safeSendError(emitter, "文档分析失败，请稍后重试");
                SseHelper.safeSendDone(emitter);
            }
        }).start();

        return emitter;
    }

    /**
     * 根据目录数据导出 Word 文档（支持样式配置和模板）。
     */
    @PostMapping("/export-word")
    public ResponseEntity<byte[]> exportWord(@RequestBody WordExportRequest request) {
        try {
            WordExportService.ExportResult result;

            // 优先级：样式配置 > 模板 > fallback
            if (request.getStyles() != null) {
                // 样式配置模式（不使用模板）
                result = wordExportService.exportOutline(request);
            } else {
                // 尝试使用模板导出
                Path templatePath = templateService.resolveTemplate(request.getTemplate());
                if (templatePath != null && Files.exists(templatePath)) {
                    result = wordExportService.exportWithTemplate(request, templatePath);
                } else {
                    result = wordExportService.exportOutline(request); // fallback
                }
            }

            byte[] bytes = result.inputStream().readAllBytes();

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType(
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
            result.headers().forEach(headers::set);

            return new ResponseEntity<>(bytes, headers, HttpStatus.OK);

        } catch (Exception e) {
            log.error("导出Word失败", e);
            throw new AppException("导出Word失败: " + e.getMessage());
        }
    }
}
