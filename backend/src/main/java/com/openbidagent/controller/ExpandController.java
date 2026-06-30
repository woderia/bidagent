package com.openbidagent.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openbidagent.exception.AppException;
import com.openbidagent.model.dto.FileUploadResponse;
import com.openbidagent.service.ExpandService;
import com.openbidagent.service.FileService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * 标书扩写 API。
 */
@Slf4j
@RestController
@RequestMapping("/api/expand")
public class ExpandController {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final FileService fileService;
    private final ExpandService expandService;

    public ExpandController(FileService fileService, ExpandService expandService) {
        this.fileService = fileService;
        this.expandService = expandService;
    }

    /**
     * 上传扩写参考文档并提取旧目录。
     */
    @PostMapping("/upload")
    public FileUploadResponse uploadFile(@RequestParam("file") MultipartFile file) {
        try {
            if (!FileService.isSupportedDocument(file.getContentType())) {
                return new FileUploadResponse(false, "不支持的文件类型，请上传PDF或Word文档", null, null);
            }

            String fileContent = fileService.processUploadedFile(file);
            Map<String, Object> outline = expandService.generateExpandOutline(fileContent);
            String outlineJson = MAPPER.writeValueAsString(outline);

            return new FileUploadResponse(
                    true,
                    "文件 " + file.getOriginalFilename() + " 上传成功",
                    fileContent,
                    outlineJson
            );

        } catch (AppException e) {
            return new FileUploadResponse(false, e.getMessage(), null, null);
        } catch (Exception e) {
            log.error("方案扩写文件处理失败", e);
            return new FileUploadResponse(false, "文件处理失败: " + e.getMessage(), null, null);
        }
    }
}
