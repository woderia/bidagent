package com.openbidagent.service;

import com.openbidagent.model.dto.TemplateInfo;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.*;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;

/**
 * 模板管理服务 — 管理 Word 模板文件的上传、列表、删除和解析。
 */
@Slf4j
@Service
public class TemplateService {

    private static final String DEFAULT_TEMPLATE_NAME = "default";
    private static final String DEFAULT_TEMPLATE_FILENAME = "default.docx";
    private static final String VERSION_FILE = ".template_version";
    private static final int CURRENT_TEMPLATE_VERSION = 2;

    // 需要检测的关键样式
    private static final Map<String, String> REQUIRED_STYLES = new LinkedHashMap<>();
    static {
        REQUIRED_STYLES.put("Heading1", "标题 1");
        REQUIRED_STYLES.put("Heading2", "标题 2");
        REQUIRED_STYLES.put("Heading3", "标题 3");
        REQUIRED_STYLES.put("Normal", "正文");
        REQUIRED_STYLES.put("TableGrid", "表格网格");
        REQUIRED_STYLES.put("ListBullet", "列表符号");
        REQUIRED_STYLES.put("ListNumber", "列表编号");
    }

    private final Path templatesDir;

    public TemplateService() {
        String home = System.getProperty("user.home");
        this.templatesDir = Paths.get(home, "write_helper", "templates");
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(templatesDir);
            // 确保默认模板存在
            getDefaultTemplatePath();
        } catch (IOException e) {
            log.warn("无法创建模板目录: {}", templatesDir, e);
        }
    }

    /**
     * 获取模板目录。
     */
    public Path getTemplatesDir() {
        return templatesDir;
    }

    /**
     * 获取默认模板路径。始终使用 POI 生成，通过版本号控制更新。
     */
    public Path getDefaultTemplatePath() {
        Path defaultPath = templatesDir.resolve(DEFAULT_TEMPLATE_FILENAME);
        Path versionFile = templatesDir.resolve(VERSION_FILE);

        // 检查是否需要（重新）生成默认模板
        boolean needsGeneration = false;
        if (!Files.exists(defaultPath)) {
            needsGeneration = true;
        } else {
            // 检查版本号
            int currentVersion = readVersion(versionFile);
            if (currentVersion < CURRENT_TEMPLATE_VERSION) {
                needsGeneration = true;
                log.info("默认模板版本过旧 ({}→{})，将重新生成", currentVersion, CURRENT_TEMPLATE_VERSION);
            }
        }

        if (needsGeneration) {
            try {
                Files.createDirectories(templatesDir);
                createDefaultTemplate(defaultPath);
                writeVersion(versionFile, CURRENT_TEMPLATE_VERSION);
                log.info("已生成默认模板: {}", defaultPath);
            } catch (IOException e) {
                log.warn("生成默认模板失败: {}", e.getMessage(), e);
            }
        }

        return defaultPath;
    }

    private int readVersion(Path versionFile) {
        try {
            if (Files.exists(versionFile)) {
                return Integer.parseInt(Files.readString(versionFile).strip());
            }
        } catch (Exception e) {
            // ignore
        }
        return 0;
    }

    private void writeVersion(Path versionFile, int version) {
        try {
            Files.writeString(versionFile, String.valueOf(version));
        } catch (IOException e) {
            log.warn("写入模板版本失败: {}", e.getMessage());
        }
    }

    /**
     * 用 POI 创建默认模板（仅使用 lite schemas 支持的类型）。
     *
     * 预设样式：
     *   Heading 1:  黑体 三号(16pt) 加粗 段前24磅 段后12磅
     *   Heading 2:  黑体 四号(14pt) 加粗 段前18磅 段后8磅
     *   Heading 3:  黑体 小四(12pt) 加粗 段前12磅 段后6磅
     *   Normal:     宋体 小四(12pt) 首行缩进2字符 行距1.5倍 段后6磅
     *   TableGrid:  宋体 五号 全边框 表头行灰底加粗
     *   封面:       含 {{project_name}}、{{date}} 占位符
     */
    private void createDefaultTemplate(Path path) {
        try (XWPFDocument doc = new XWPFDocument()) {
            CTStyles ctStyles = CTStyles.Factory.newInstance();

            // ---- Heading 1: 黑体 16pt 加粗 ----
            CTStyle h1 = CTStyle.Factory.newInstance();
            h1.setStyleId("Heading1");
            h1.setType(STStyleType.PARAGRAPH);
            h1.addNewName().setVal("heading 1");
            CTRPr h1rpr = h1.addNewRPr();
            h1rpr.addNewB();
            h1rpr.addNewSz().setVal(BigInteger.valueOf(32)); // 16pt = 32 half-pt
            h1rpr.addNewRFonts().setAscii("黑体");
            h1rpr.addNewRFonts().setEastAsia("黑体");
            CTPPrGeneral h1ppr = h1.addNewPPr();
            h1ppr.addNewSpacing().setBefore(BigInteger.valueOf(480));  // 24pt
            h1ppr.addNewSpacing().setAfter(BigInteger.valueOf(240));   // 12pt
            h1ppr.addNewSpacing().setLine(BigInteger.valueOf(360));    // 1.5x
            h1ppr.addNewSpacing().setLineRule(STLineSpacingRule.AUTO);
            ctStyles.addNewStyle().set(h1);

            // ---- Heading 2: 黑体 14pt 加粗 ----
            CTStyle h2 = CTStyle.Factory.newInstance();
            h2.setStyleId("Heading2");
            h2.setType(STStyleType.PARAGRAPH);
            h2.addNewName().setVal("heading 2");
            CTRPr h2rpr = h2.addNewRPr();
            h2rpr.addNewB();
            h2rpr.addNewSz().setVal(BigInteger.valueOf(28)); // 14pt
            h2rpr.addNewRFonts().setAscii("黑体");
            h2rpr.addNewRFonts().setEastAsia("黑体");
            CTPPrGeneral h2ppr = h2.addNewPPr();
            h2ppr.addNewSpacing().setBefore(BigInteger.valueOf(360));  // 18pt
            h2ppr.addNewSpacing().setAfter(BigInteger.valueOf(160));   // 8pt
            h2ppr.addNewSpacing().setLine(BigInteger.valueOf(360));
            h2ppr.addNewSpacing().setLineRule(STLineSpacingRule.AUTO);
            ctStyles.addNewStyle().set(h2);

            // ---- Heading 3: 黑体 12pt 加粗 ----
            CTStyle h3 = CTStyle.Factory.newInstance();
            h3.setStyleId("Heading3");
            h3.setType(STStyleType.PARAGRAPH);
            h3.addNewName().setVal("heading 3");
            CTRPr h3rpr = h3.addNewRPr();
            h3rpr.addNewB();
            h3rpr.addNewSz().setVal(BigInteger.valueOf(24)); // 12pt
            h3rpr.addNewRFonts().setAscii("黑体");
            h3rpr.addNewRFonts().setEastAsia("黑体");
            CTPPrGeneral h3ppr = h3.addNewPPr();
            h3ppr.addNewSpacing().setBefore(BigInteger.valueOf(240));  // 12pt
            h3ppr.addNewSpacing().setAfter(BigInteger.valueOf(120));   // 6pt
            h3ppr.addNewSpacing().setLine(BigInteger.valueOf(360));
            h3ppr.addNewSpacing().setLineRule(STLineSpacingRule.AUTO);
            ctStyles.addNewStyle().set(h3);

            // ---- Normal: 宋体 12pt 首行缩进2字符 行距1.5x 段后6pt ----
            CTStyle normal = CTStyle.Factory.newInstance();
            normal.setStyleId("Normal");
            normal.setType(STStyleType.PARAGRAPH);
            normal.addNewName().setVal("Normal");
            CTRPr normalRpr = normal.addNewRPr();
            normalRpr.addNewSz().setVal(BigInteger.valueOf(24)); // 12pt
            normalRpr.addNewRFonts().setAscii("宋体");
            normalRpr.addNewRFonts().setEastAsia("宋体");
            CTPPrGeneral normalPpr = normal.addNewPPr();
            normalPpr.addNewSpacing().setAfter(BigInteger.valueOf(120)); // 6pt
            normalPpr.addNewSpacing().setLine(BigInteger.valueOf(360));  // 1.5x
            normalPpr.addNewSpacing().setLineRule(STLineSpacingRule.AUTO);
            // 首行缩进 2字符 = 480 twips (24pt * 2 = 48pt → 48*20 = 960 twips? 实际上中文2字符≈2em≈24pt*2)
            // 用 ind 的 firstLineChars 属性（单位是百分之一字符）
            CTInd normalInd = normalPpr.addNewInd();
            normalInd.setFirstLineChars(BigInteger.valueOf(200)); // 200 = 2字符
            ctStyles.addNewStyle().set(normal);

            // ---- TableGrid ----
            CTStyle tableGrid = CTStyle.Factory.newInstance();
            tableGrid.setStyleId("TableGrid");
            tableGrid.setType(STStyleType.TABLE);
            tableGrid.addNewName().setVal("Table Grid");
            CTRPr tgRpr = tableGrid.addNewRPr();
            tgRpr.addNewSz().setVal(BigInteger.valueOf(21)); // 10.5pt 五号
            tgRpr.addNewRFonts().setAscii("宋体");
            tgRpr.addNewRFonts().setEastAsia("宋体");
            // 表格边框
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPrBase tgTblPr = tableGrid.addNewTblPr();
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblBorders tgBorders = tgTblPr.addNewTblBorders();
            setSimpleBorder(tgBorders.addNewTop());
            setSimpleBorder(tgBorders.addNewLeft());
            setSimpleBorder(tgBorders.addNewBottom());
            setSimpleBorder(tgBorders.addNewRight());
            setSimpleBorder(tgBorders.addNewInsideH());
            setSimpleBorder(tgBorders.addNewInsideV());
            ctStyles.addNewStyle().set(tableGrid);

            // ---- ListBullet ----
            CTStyle listBullet = CTStyle.Factory.newInstance();
            listBullet.setStyleId("ListBullet");
            listBullet.setType(STStyleType.PARAGRAPH);
            listBullet.addNewName().setVal("List Bullet");
            CTRPr lbRpr = listBullet.addNewRPr();
            lbRpr.addNewSz().setVal(BigInteger.valueOf(24));
            lbRpr.addNewRFonts().setAscii("宋体");
            lbRpr.addNewRFonts().setEastAsia("宋体");
            CTPPrGeneral lbPpr = listBullet.addNewPPr();
            lbPpr.addNewSpacing().setAfter(BigInteger.valueOf(60));
            lbPpr.addNewSpacing().setLine(BigInteger.valueOf(360));
            lbPpr.addNewSpacing().setLineRule(STLineSpacingRule.AUTO);
            CTInd lbInd = lbPpr.addNewInd();
            lbInd.setLeft(BigInteger.valueOf(720)); // 0.5 inch
            lbInd.setHanging(BigInteger.valueOf(360));
            ctStyles.addNewStyle().set(listBullet);

            // ---- ListNumber ----
            CTStyle listNumber = CTStyle.Factory.newInstance();
            listNumber.setStyleId("ListNumber");
            listNumber.setType(STStyleType.PARAGRAPH);
            listNumber.addNewName().setVal("List Number");
            CTRPr lnRpr = listNumber.addNewRPr();
            lnRpr.addNewSz().setVal(BigInteger.valueOf(24));
            lnRpr.addNewRFonts().setAscii("宋体");
            lnRpr.addNewRFonts().setEastAsia("宋体");
            CTPPrGeneral lnPpr = listNumber.addNewPPr();
            lnPpr.addNewSpacing().setAfter(BigInteger.valueOf(60));
            lnPpr.addNewSpacing().setLine(BigInteger.valueOf(360));
            lnPpr.addNewSpacing().setLineRule(STLineSpacingRule.AUTO);
            CTInd lnInd = lnPpr.addNewInd();
            lnInd.setLeft(BigInteger.valueOf(720));
            lnInd.setHanging(BigInteger.valueOf(360));
            ctStyles.addNewStyle().set(listNumber);

            doc.createStyles().setStyles(ctStyles);

            // ===== 封面页 =====
            // 空行间距
            for (int i = 0; i < 6; i++) {
                doc.createParagraph();
            }

            // 项目名称占位符
            XWPFParagraph coverTitle = doc.createParagraph();
            coverTitle.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun titleRun = coverTitle.createRun();
            titleRun.setText("{{project_name}}");
            titleRun.setBold(true);
            titleRun.setFontSize(26);
            titleRun.setFontFamily("黑体");

            doc.createParagraph(); // 空行

            // 日期占位符
            XWPFParagraph coverDate = doc.createParagraph();
            coverDate.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun dateRun = coverDate.createRun();
            dateRun.setText("{{date}}");
            dateRun.setFontSize(14);
            dateRun.setFontFamily("宋体");

            // 分页
            XWPFParagraph pageBreak = doc.createParagraph();
            pageBreak.setPageBreak(true);

            // 写入文件
            try (OutputStream os = Files.newOutputStream(path)) {
                doc.write(os);
            }
        } catch (Exception e) {
            log.error("创建默认模板失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 设置简单单线边框。
     */
    private void setSimpleBorder(org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder border) {
        border.setVal(STBorder.SINGLE);
        border.setSz(BigInteger.valueOf(4));
        border.setSpace(BigInteger.valueOf(0));
        border.setColor("000000");
    }

    /**
     * 上传模板文件。
     */
    public TemplateInfo uploadTemplate(MultipartFile file, String name) throws IOException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("模板名称不能为空");
        }
        if (DEFAULT_TEMPLATE_NAME.equals(name)) {
            throw new IllegalArgumentException("不能使用 'default' 作为模板名称");
        }

        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || !originalFilename.toLowerCase().endsWith(".docx")) {
            throw new IllegalArgumentException("请上传 .docx 格式的模板文件");
        }

        String filename = sanitizeFilename(name) + ".docx";
        Path targetPath = templatesDir.resolve(filename);
        Files.createDirectories(templatesDir);
        file.transferTo(targetPath.toFile());

        log.info("模板已上传: {} -> {}", name, targetPath);
        return parseTemplate(targetPath, name, false);
    }

    /**
     * 列出所有模板。
     */
    public List<TemplateInfo> listTemplates() {
        List<TemplateInfo> result = new ArrayList<>();

        // 确保默认模板在列表中
        Path defaultPath = getDefaultTemplatePath();
        if (Files.exists(defaultPath)) {
            result.add(parseTemplate(defaultPath, DEFAULT_TEMPLATE_NAME, true));
        }

        // 扫描其他模板
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(templatesDir, "*.docx")) {
            for (Path entry : stream) {
                String fname = entry.getFileName().toString();
                if (DEFAULT_TEMPLATE_FILENAME.equals(fname)) continue;

                String templateName = fname.substring(0, fname.length() - 5); // remove .docx
                result.add(parseTemplate(entry, templateName, false));
            }
        } catch (IOException e) {
            log.warn("扫描模板目录失败: {}", e.getMessage());
        }

        return result;
    }

    /**
     * 删除指定模板（不允许删除默认模板）。
     */
    public void deleteTemplate(String name) throws IOException {
        if (DEFAULT_TEMPLATE_NAME.equals(name)) {
            throw new IllegalArgumentException("不允许删除默认模板");
        }

        String filename = sanitizeFilename(name) + ".docx";
        Path targetPath = templatesDir.resolve(filename);
        if (Files.exists(targetPath)) {
            Files.delete(targetPath);
            log.info("模板已删除: {}", name);
        } else {
            throw new IllegalArgumentException("模板不存在: " + name);
        }
    }

    /**
     * 根据名称解析模板文件路径。null/空名称返回默认模板。
     */
    public Path resolveTemplate(String name) {
        if (name == null || name.isBlank() || DEFAULT_TEMPLATE_NAME.equals(name)) {
            return getDefaultTemplatePath();
        }

        String filename = sanitizeFilename(name) + ".docx";
        Path path = templatesDir.resolve(filename);
        return Files.exists(path) ? path : null;
    }

    /**
     * 解析模板样式信息。
     */
    public TemplateInfo parseTemplate(Path path, String name, boolean isDefault) {
        TemplateInfo info = new TemplateInfo();
        info.setName(name);
        info.setFilename(path.getFileName().toString());
        info.setDefault(isDefault);
        info.setWarnings(new ArrayList<>());

        Map<String, TemplateInfo.StyleInfo> styles = new LinkedHashMap<>();
        for (var entry : REQUIRED_STYLES.entrySet()) {
            TemplateInfo.StyleInfo si = new TemplateInfo.StyleInfo();
            si.setFound(false);
            si.setDisplayName(entry.getValue());
            styles.put(entry.getKey(), si);
        }

        try (FileInputStream fis = new FileInputStream(path.toFile());
             XWPFDocument doc = new XWPFDocument(fis)) {

            // 提取样式 — 使用 getStyle() 逐个检测
            XWPFStyles docStyles = doc.getStyles();
            if (docStyles != null) {
                for (String styleId : REQUIRED_STYLES.keySet()) {
                    if (docStyles.styleExist(styleId)) {
                        XWPFStyle style = docStyles.getStyle(styleId);
                        TemplateInfo.StyleInfo si = styles.get(styleId);
                        si.setFound(true);
                        if (style.getName() != null) {
                            si.setDisplayName(style.getName());
                        }
                    }
                }
            }

            // 检测缺失样式
            for (var entry : styles.entrySet()) {
                if (!entry.getValue().isFound()) {
                    info.getWarnings().add("缺少样式: " + entry.getValue().getDisplayName() + " (" + entry.getKey() + ")");
                }
            }

            // 预置段落数
            info.setPreExistingParagraphs(doc.getParagraphs().size());

            // 页面设置
            info.setPageSetup(detectPageSetup(doc));

        } catch (Exception e) {
            log.warn("解析模板失败: {} - {}", path, e.getMessage());
            info.getWarnings().add("模板解析失败: " + e.getMessage());
        }

        info.setStyles(styles);
        return info;
    }

    /**
     * 获取模板原始字节（供前端下载）。
     */
    public byte[] getTemplateBytes(String name) throws IOException {
        Path path;
        if (DEFAULT_TEMPLATE_NAME.equals(name) || name == null || name.isBlank()) {
            path = getDefaultTemplatePath();
        } else {
            String filename = sanitizeFilename(name) + ".docx";
            path = templatesDir.resolve(filename);
        }

        if (!Files.exists(path)) {
            throw new FileNotFoundException("模板文件不存在: " + name);
        }

        return Files.readAllBytes(path);
    }

    /**
     * 检测页面设置（如 A4）。
     */
    private String detectPageSetup(XWPFDocument doc) {
        try {
            CTDocument1 ctDoc = doc.getDocument();
            CTBody body = ctDoc.getBody();
            if (body != null && body.isSetSectPr()) {
                CTSectPr sectPr = body.getSectPr();
                // Use reflection to access page size to avoid CTPgSz import issues
                try {
                    Object pgSz = sectPr.getClass().getMethod("getPgSz").invoke(sectPr);
                    if (pgSz != null) {
                        java.math.BigInteger w = (java.math.BigInteger) pgSz.getClass().getMethod("getW").invoke(pgSz);
                        java.math.BigInteger h = (java.math.BigInteger) pgSz.getClass().getMethod("getH").invoke(pgSz);
                        if (w != null && h != null) {
                            long width = w.longValue();
                            long height = h.longValue();
                            // A4: 11906 x 16838 twips (210mm x 297mm)
                            if (Math.abs(width - 11906) < 100 && Math.abs(height - 16838) < 100) {
                                return "A4";
                            } else if (Math.abs(width - 12240) < 100 && Math.abs(height - 15840) < 100) {
                                return "Letter";
                            } else {
                                return String.format("自定义 (%.0fmm x %.0fmm)",
                                        width * 25.4 / 1440, height * 25.4 / 1440);
                            }
                        }
                    }
                } catch (NoSuchMethodException e) {
                    // PgSz not available, ignore
                }
            }
        } catch (Exception e) {
            log.debug("页面设置检测失败: {}", e.getMessage());
        }
        return "未知";
    }

    private String sanitizeFilename(String name) {
        return name.replaceAll("[^a-zA-Z0-9\\u4e00-\\u9fff_-]", "_");
    }
}
