package com.openbidagent.controller;

import com.openbidagent.exception.AppException;
import com.openbidagent.model.dto.TemplateInfo;
import com.openbidagent.service.TemplateService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

/**
 * 模板管理 API。
 */
@Slf4j
@RestController
@RequestMapping("/api/template")
public class TemplateController {

    private final TemplateService templateService;

    public TemplateController(TemplateService templateService) {
        this.templateService = templateService;
    }

    /**
     * 上传模板文件。
     */
    @PostMapping("/upload")
    public TemplateInfo uploadTemplate(
            @RequestParam("file") MultipartFile file,
            @RequestParam("name") String name) {
        try {
            return templateService.uploadTemplate(file, name);
        } catch (IllegalArgumentException e) {
            throw new AppException(e.getMessage());
        } catch (Exception e) {
            log.error("上传模板失败", e);
            throw new AppException("上传模板失败: " + e.getMessage());
        }
    }

    /**
     * 获取模板列表。
     */
    @GetMapping("/list")
    public List<TemplateInfo> listTemplates() {
        return templateService.listTemplates();
    }

    /**
     * 删除指定模板。
     */
    @DeleteMapping("/{name}")
    public ResponseEntity<Void> deleteTemplate(@PathVariable String name) {
        try {
            templateService.deleteTemplate(name);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            throw new AppException(e.getMessage());
        } catch (Exception e) {
            log.error("删除模板失败", e);
            throw new AppException("删除模板失败: " + e.getMessage());
        }
    }

    /**
     * 获取模板样式信息。
     */
    @GetMapping("/{name}/info")
    public TemplateInfo getTemplateInfo(@PathVariable String name) {
        Path path = templateService.resolveTemplate(name);
        if (path == null) {
            throw new AppException("模板不存在: " + name);
        }
        boolean isDefault = "default".equals(name);
        return templateService.parseTemplate(path, name, isDefault);
    }

    /**
     * 下载模板原文件。
     */
    @GetMapping("/{name}/download")
    public ResponseEntity<byte[]> downloadTemplate(@PathVariable String name) {
        try {
            byte[] bytes = templateService.getTemplateBytes(name);
            String filename = name + ".docx";
            String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType(
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
            headers.set("Content-Disposition", "attachment; filename*=UTF-8''" + encodedFilename);

            return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
        } catch (Exception e) {
            log.error("下载模板失败", e);
            throw new AppException("下载模板失败: " + e.getMessage());
        }
    }
}
