package com.openbidagent.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 文件处理服务 - 上传、解析 PDF/Word 文档。
 */
@Slf4j
@Service
public class FileService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    );

    private static final String IMAGE_UPLOAD_URL = "https://mt.agnet.top/image/upload";
    private static final int IMAGE_UPLOAD_TIMEOUT = 30;

    @Value("${app.upload-dir:uploads}")
    private String uploadDir;

    @Value("${app.max-file-size:10485760}")
    private long maxFileSize;

    /**
     * 判断文件类型是否受支持。
     */
    public static boolean isSupportedDocument(String contentType) {
        return contentType != null && ALLOWED_TYPES.contains(contentType);
    }

    /**
     * 处理上传文件并提取文本内容。
     */
    public String processUploadedFile(MultipartFile file) throws Exception {
        if (file.getSize() > maxFileSize) {
            throw new RuntimeException("文件大小超过限制 (" + (maxFileSize / 1024 / 1024) + "MB)");
        }

        Path filePath = saveUploadedFile(file);
        try {
            String contentType = file.getContentType();
            if ("application/pdf".equals(contentType)) {
                return extractTextFromPdf(filePath);
            } else {
                return extractTextFromDocx(filePath);
            }
        } finally {
            safeFileCleanup(filePath);
        }
    }

    /**
     * 保存上传文件到本地。
     */
    private Path saveUploadedFile(MultipartFile file) throws IOException {
        Path dir = Paths.get(uploadDir).toAbsolutePath();
        Files.createDirectories(dir);

        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "unknown_file";
        int dotIndex = originalName.lastIndexOf('.');
        String name = dotIndex > 0 ? originalName.substring(0, dotIndex) : originalName;
        String ext = dotIndex > 0 ? originalName.substring(dotIndex) : "";
        String newFileName = name + "_" + timestamp + ext;

        Path filePath = dir.resolve(newFileName);
        file.transferTo(filePath.toFile());
        return filePath;
    }

    /**
     * 从 PDF 提取文本内容。
     */
    private String extractTextFromPdf(Path filePath) {
        try (PDDocument document = Loader.loadPDF(filePath.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            StringBuilder sb = new StringBuilder();

            int totalPages = document.getNumberOfPages();
            for (int page = 1; page <= totalPages; page++) {
                sb.append("\n--- 第 ").append(page).append(" 页 ---\n");
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(document);
                if (text != null && !text.isBlank()) {
                    sb.append(text);
                }

                // 尝试提取表格（简易方式：通过行结构推断）
                // PDFBox 不原生支持表格提取，这里用文本行分析
            }

            // 尝试提取图片
            int globalImgCounter = 1;
            List<String> imageReferences = new ArrayList<>();

            for (int page = 0; page < totalPages; page++) {
                PDPage pdPage = document.getPage(page);
                PDResources resources = pdPage.getResources();
                if (resources == null) continue;

                for (var name : resources.getXObjectNames()) {
                    try {
                        var xObject = resources.getXObject(name);
                        if (xObject instanceof PDImageXObject imageXObject) {
                            java.awt.image.BufferedImage image = imageXObject.getImage();
                            java.io.ByteArrayOutputStream imgBaos = new java.io.ByteArrayOutputStream();
                            javax.imageio.ImageIO.write(image, "jpg", imgBaos);
                            byte[] imageData = imgBaos.toByteArray();
                            String filename = "pdf_page" + (page + 1) + "_img" + globalImgCounter + ".jpg";
                            String imageUrl = uploadImageToServer(imageData, filename);
                            if (imageUrl != null) {
                                imageReferences.add("[图片" + globalImgCounter + "]: " + imageUrl);
                                globalImgCounter++;
                            }
                        }
                    } catch (Exception e) {
                        log.warn("提取PDF第{}页图片失败: {}", page + 1, e.getMessage());
                    }
                }
            }

            if (!imageReferences.isEmpty()) {
                sb.append("\n\n--- 图片引用 ---\n");
                sb.append(String.join("\n", imageReferences));
            }

            return sb.toString().strip();

        } catch (Exception e) {
            throw new RuntimeException("PDF文件读取失败: " + e.getMessage());
        }
    }

    /**
     * 从 Word 文档提取文本内容。
     */
    private String extractTextFromDocx(Path filePath) {
        try (FileInputStream fis = new FileInputStream(filePath.toFile());
             XWPFDocument document = new XWPFDocument(fis)) {

            StringBuilder sb = new StringBuilder();
            int globalImgCounter = 1;
            List<String> imageReferences = new ArrayList<>();

            // 提取段落文本
            for (XWPFParagraph paragraph : document.getParagraphs()) {
                String text = paragraph.getText().strip();
                if (!text.isEmpty()) {
                    sb.append(text).append("\n");
                }
            }

            // 提取表格内容
            int tableNum = 1;
            for (XWPFTable table : document.getTables()) {
                sb.append("\n[表格 ").append(tableNum).append("]\n");
                for (XWPFTableRow row : table.getRows()) {
                    List<String> cells = new ArrayList<>();
                    for (XWPFTableCell cell : row.getTableCells()) {
                        cells.add(cell.getText().strip());
                    }
                    sb.append(String.join(" | ", cells)).append("\n");
                }
                sb.append("[表格结束]\n");
                tableNum++;
            }

            // 提取图片
            for (XWPFPictureData pictureData : document.getAllPictures()) {
                try {
                    byte[] imageData = pictureData.getData();
                    String ext = pictureData.suggestFileExtension();
                    if (ext == null || ext.isEmpty()) ext = "jpg";
                    String filename = "docx_img" + globalImgCounter + "." + ext;
                    String imageUrl = uploadImageToServer(imageData, filename);
                    if (imageUrl != null) {
                        imageReferences.add("[图片" + globalImgCounter + "]: " + imageUrl);
                        globalImgCounter++;
                    }
                } catch (Exception e) {
                    log.warn("提取Word文档图片失败: {}", e.getMessage());
                }
            }

            if (!imageReferences.isEmpty()) {
                sb.append("\n\n--- 图片引用 ---\n");
                sb.append(String.join("\n", imageReferences));
            }

            return sb.toString().strip();

        } catch (Exception e) {
            throw new RuntimeException("Word文档读取失败: " + e.getMessage());
        }
    }

    /**
     * 上传图片到外部服务器。
     */
    private String uploadImageToServer(byte[] imageData, String filename) {
        try {
            RestTemplate restTemplate = new RestTemplate();
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);

            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            ByteArrayResource resource = new ByteArrayResource(imageData) {
                @Override
                public String getFilename() {
                    return filename;
                }
            };
            body.add("file", resource);

            HttpEntity<MultiValueMap<String, Object>> requestEntity = new HttpEntity<>(body, headers);
            ResponseEntity<Map> response = restTemplate.postForEntity(IMAGE_UPLOAD_URL, requestEntity, Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Object fileUrl = response.getBody().get("file_url");
                return fileUrl != null ? fileUrl.toString() : null;
            }

            log.warn("图片上传失败，状态码: {}", response.getStatusCode());
            return null;

        } catch (Exception e) {
            log.warn("图片上传异常: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 安全删除文件。
     */
    private void safeFileCleanup(Path filePath) {
        try {
            Files.deleteIfExists(filePath);
        } catch (Exception e) {
            log.warn("无法删除文件 {}: {}", filePath, e.getMessage());
        }
    }

    /**
     * 内部 ByteArrayResource 子类，支持 getFilename。
     */
    private static abstract class ByteArrayResource extends org.springframework.core.io.ByteArrayResource {
        public ByteArrayResource(byte[] byteArray) {
            super(byteArray);
        }
    }
}
