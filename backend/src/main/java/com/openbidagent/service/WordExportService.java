package com.openbidagent.service;

import com.openbidagent.model.dto.ExportStylesDto;
import com.openbidagent.model.dto.WordExportOutlineItem;
import com.openbidagent.model.dto.WordExportRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.*;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Word 导出服务 — 支持模板加载和 Markdown 内容渲染。
 */
@Slf4j
@Service
public class WordExportService {

    private static final String FONT_NAME = "宋体";

    // 当前导出使用的字体（在 exportOutline 中设置，供渲染方法读取）
    private String currentBodyFont = FONT_NAME;
    private String currentHeadingFont = FONT_NAME;
    private boolean currentHeadingBold = true;

    // ==================== Public API ====================

    /**
     * 使用模板导出 Word 文档。
     */
    public ExportResult exportWithTemplate(WordExportRequest request, Path templatePath) {
        try (FileInputStream fis = new FileInputStream(templatePath.toFile());
             XWPFDocument doc = new XWPFDocument(fis)) {

            // 1. 替换占位符
            Map<String, String> variables = buildVariables(request);
            replacePlaceholders(doc, variables);

            // 2. 追加目录和正文内容
            addOutlineItems(doc, request.getOutline(), 1);

            // 3. 输出
            return buildResult(doc, request.getProjectName());

        } catch (Exception e) {
            log.error("模板导出失败，尝试 fallback: {}", e.getMessage(), e);
            return exportOutline(request); // fallback
        }
    }

    /**
     * 无模板导出（支持用户样式配置）。
     */
    public ExportResult exportOutline(WordExportRequest request) {
        try (XWPFDocument doc = new XWPFDocument()) {
            ExportStylesDto styles = request.getStyles();

            if (styles != null) {
                currentBodyFont = styles.getBodyFont() != null ? styles.getBodyFont() : FONT_NAME;
                currentHeadingFont = styles.getHeadingFont() != null ? styles.getHeadingFont() : FONT_NAME;
                currentHeadingBold = styles.getHeadingBold() == null || styles.getHeadingBold();
                initDocumentStyles(doc, styles);
                applyPageSetup(doc, styles);
            } else {
                currentBodyFont = FONT_NAME;
                currentHeadingFont = FONT_NAME;
                currentHeadingBold = true;
                initDocumentStyles(doc);
            }

            addDocumentIntro(doc, request.getProjectName());
            addOutlineItems(doc, request.getOutline(), 1);
            return buildResult(doc, request.getProjectName());
        } catch (Exception e) {
            throw new RuntimeException("导出Word失败: " + e.getMessage(), e);
        }
    }

    // ==================== 内部工具方法 ====================

    private ExportResult buildResult(XWPFDocument doc, String projectName) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        doc.write(baos);
        byte[] bytes = baos.toByteArray();

        String filename = (projectName != null ? projectName : "标书文档") + ".docx";
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Disposition", "attachment; filename*=UTF-8''" + encodedFilename);

        return new ExportResult(new ByteArrayInputStream(bytes), headers);
    }

    /**
     * 构建占位符变量映射（内置 + 用户自定义）。
     */
    private Map<String, String> buildVariables(WordExportRequest request) {
        Map<String, String> vars = new LinkedHashMap<>();

        // 内置变量
        vars.put("project_name", request.getProjectName() != null ? request.getProjectName() : "投标技术文件");
        vars.put("project_overview", "");
        vars.put("date", LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy年MM月dd日")));

        // 用户自定义变量覆盖
        if (request.getVariables() != null) {
            vars.putAll(request.getVariables());
        }

        return vars;
    }

    /**
     * 替换文档中的 {{xxx}} 占位符。
     * 处理 Word 可能将占位符拆分到多个 Run 的问题。
     */
    private void replacePlaceholders(XWPFDocument doc, Map<String, String> variables) {
        // 处理文档正文段落
        for (XWPFParagraph para : doc.getParagraphs()) {
            replaceInParagraph(para, variables);
        }

        // 处理页眉页脚
        for (XWPFHeader header : doc.getHeaderList()) {
            for (XWPFParagraph para : header.getParagraphs()) {
                replaceInParagraph(para, variables);
            }
        }
        for (XWPFFooter footer : doc.getFooterList()) {
            for (XWPFParagraph para : footer.getParagraphs()) {
                replaceInParagraph(para, variables);
            }
        }

        // 处理表格中的段落
        for (XWPFTable table : doc.getTables()) {
            for (XWPFTableRow row : table.getRows()) {
                for (XWPFTableCell cell : row.getTableCells()) {
                    for (XWPFParagraph para : cell.getParagraphs()) {
                        replaceInParagraph(para, variables);
                    }
                }
            }
        }
    }

    /**
     * 替换单个段落中的占位符（处理 Run 拆分问题）。
     */
    private void replaceInParagraph(XWPFParagraph para, Map<String, String> variables) {
        List<XWPFRun> runs = para.getRuns();
        if (runs == null || runs.isEmpty()) return;

        // 合并所有 Run 的文本
        StringBuilder fullText = new StringBuilder();
        for (XWPFRun run : runs) {
            String text = run.getText(0);
            if (text != null) {
                fullText.append(text);
            }
        }

        String merged = fullText.toString();
        boolean hasPlaceholder = merged.contains("{{");
        if (!hasPlaceholder) return;

        // 执行替换
        String replaced = merged;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            replaced = replaced.replace("{{" + entry.getKey() + "}}", entry.getValue());
        }

        // 如果文本有变化，写回 Run
        if (!replaced.equals(merged)) {
            // 保留第一个 Run 的格式，清空其余 Run
            if (!runs.isEmpty()) {
                runs.get(0).setText(replaced, 0);
                for (int i = 1; i < runs.size(); i++) {
                    runs.get(i).setText("", 0);
                }
            }
        }
    }

    // ==================== 目录项递归写入 ====================

    private void addOutlineItems(XWPFDocument doc, List<WordExportOutlineItem> items, int level) {
        if (items == null) return;

        for (WordExportOutlineItem item : items) {
            // 创建标题段落
            addHeadingParagraph(doc, item.getId() + " " + item.getTitle(), level);

            // 叶子节点写入正文，否则递归子节点
            if (item.getChildren() == null || item.getChildren().isEmpty()) {
                String content = item.getContent();
                if (content != null && !content.strip().isEmpty()) {
                    addMarkdownContent(doc, content);
                }
            } else {
                addOutlineItems(doc, item.getChildren(), level + 1);
            }
        }
    }

    /**
     * 添加标题段落，尝试使用模板样式。
     */
    private void addHeadingParagraph(XWPFDocument doc, String text, int level) {
        XWPFParagraph heading = doc.createParagraph();

        // 尝试使用模板的 Heading 样式
        String styleId = "Heading" + Math.min(level, 9);
        XWPFStyles styles = doc.getStyles();
        if (styles != null && styles.styleExist(styleId)) {
            heading.setStyle(styleId);
            XWPFRun run = heading.createRun();
            run.setText(text);
            // 显式设置字体以确保生效
            run.setFontFamily(currentHeadingFont);
            run.setBold(currentHeadingBold);
        } else if (level <= 3) {
            // 硬编码样式 fallback
            heading.setStyle("Heading" + level);
            XWPFRun run = heading.createRun();
            run.setText(text);
            run.setBold(true);
            run.setFontSize(level == 1 ? 16 : (level == 2 ? 14 : 12));
            run.setFontFamily(FONT_NAME);
        } else {
            // 超过模板定义的级别用 Normal + 加粗
            XWPFRun run = heading.createRun();
            run.setText(text);
            run.setBold(true);
            run.setFontFamily(FONT_NAME);
            heading.setSpacingBefore(120);
            heading.setSpacingAfter(60);
        }
    }

    // ==================== Markdown → Word 转换 ====================

    private void addMarkdownContent(XWPFDocument doc, String content) {
        List<Object[]> blocks = parseMarkdownBlocks(content);
        renderMarkdownBlocks(doc, blocks);
    }

    private List<Object[]> parseMarkdownBlocks(String content) {
        List<Object[]> blocks = new ArrayList<>();
        String[] lines = content.split("\n");
        int i = 0;

        while (i < lines.length) {
            String line = lines[i].stripTrailing().strip();
            if (line.isEmpty()) { i++; continue; }

            // List items
            if (line.startsWith("- ") || line.startsWith("* ") || line.matches("^\\d+\\.\\s.*")) {
                List<Object[]> items = new ArrayList<>();
                while (i < lines.length) {
                    String stripped = lines[i].stripTrailing().strip();
                    if (stripped.startsWith("- ") || stripped.startsWith("* ")) {
                        String text = stripped.replaceFirst("^[-*]\\s+", "").strip();
                        if (!text.isEmpty()) items.add(new Object[]{"unordered", null, text});
                        i++;
                    } else if (stripped.matches("^\\d+\\.\\s+.*")) {
                        Matcher m = Pattern.compile("^(\\d+)\\.\\s+(.*)$").matcher(stripped);
                        if (m.matches() && !m.group(2).strip().isEmpty()) {
                            items.add(new Object[]{"ordered", m.group(1), m.group(2).strip()});
                        }
                        i++;
                    } else break;
                }
                if (!items.isEmpty()) blocks.add(new Object[]{"list", items});
                continue;
            }

            // Table (must have | and at least 2 rows including separator)
            if (line.contains("|")) {
                List<String[]> tableRows = new ArrayList<>();
                boolean isTable = false;
                int tableStart = i;

                while (i < lines.length) {
                    String stripped = lines[i].stripTrailing().strip();
                    if (!stripped.contains("|")) break;

                    // Check if this is a separator row (|---|---|)
                    if (stripped.matches("^\\|?[-:\\s|]+\\|?$")) {
                        isTable = true;
                        i++;
                        continue;
                    }

                    // Parse cells
                    String[] cells = stripped.split("\\|");
                    List<String> filtered = new ArrayList<>();
                    for (String cell : cells) {
                        String trimmed = cell.strip();
                        if (!trimmed.isEmpty() || filtered.size() > 0) {
                            filtered.add(trimmed);
                        }
                    }
                    // Remove trailing empty cell from split
                    if (!filtered.isEmpty() && filtered.get(filtered.size() - 1).isEmpty()) {
                        filtered.remove(filtered.size() - 1);
                    }
                    if (!filtered.isEmpty()) {
                        tableRows.add(filtered.toArray(new String[0]));
                    }
                    i++;
                }

                if (isTable && tableRows.size() >= 1) {
                    blocks.add(new Object[]{"table", tableRows});
                } else {
                    // Not a real table, render as plain text paragraphs
                    i = tableStart;
                    List<String> paraLines = new ArrayList<>();
                    while (i < lines.length) {
                        String stripped = lines[i].stripTrailing().strip();
                        if (!stripped.contains("|") || stripped.isEmpty()) break;
                        paraLines.add(stripped);
                        i++;
                    }
                    if (!paraLines.isEmpty()) {
                        blocks.add(new Object[]{"paragraph", String.join(" ", paraLines)});
                    }
                }
                continue;
            }

            // Heading
            if (line.startsWith("#")) {
                Matcher m = Pattern.compile("^(#+)\\s*(.*)$").matcher(line);
                if (m.matches()) {
                    blocks.add(new Object[]{"heading", Math.min(m.group(1).length(), 9), m.group(2).strip()});
                }
                i++;
                continue;
            }

            // Paragraph
            List<String> paraLines = new ArrayList<>();
            while (i < lines.length) {
                String stripped = lines[i].stripTrailing().strip();
                if (!stripped.isEmpty() && !stripped.startsWith("-") && !stripped.startsWith("*")
                        && !stripped.contains("|") && !stripped.startsWith("#")
                        && !stripped.matches("^\\d+\\.\\s.*")) {
                    paraLines.add(stripped);
                    i++;
                } else break;
            }
            if (!paraLines.isEmpty()) {
                blocks.add(new Object[]{"paragraph", String.join(" ", paraLines)});
            } else i++;
        }
        return blocks;
    }

    @SuppressWarnings("unchecked")
    private void renderMarkdownBlocks(XWPFDocument doc, List<Object[]> blocks) {
        for (Object[] block : blocks) {
            String kind = (String) block[0];
            switch (kind) {
                case "list" -> renderList(doc, (List<Object[]>) block[1]);
                case "table" -> renderTable(doc, (List<String[]>) block[1]);
                case "heading" -> {
                    int level = (Integer) block[1];
                    addHeadingParagraph(doc, (String) block[2], level);
                }
                case "paragraph" -> addMarkdownParagraph(doc, (String) block[1]);
            }
        }
    }

    /**
     * 渲染列表项（尝试使用模板列表样式）。
     */
    private void renderList(XWPFDocument doc, List<Object[]> items) {
        XWPFStyles styles = doc.getStyles();
        boolean hasBulletStyle = styles != null && styles.styleExist("ListBullet");
        boolean hasNumberStyle = styles != null && styles.styleExist("ListNumber");

        for (Object[] item : items) {
            boolean isUnordered = "unordered".equals(item[0]);
            XWPFParagraph para = doc.createParagraph();

            if (isUnordered && hasBulletStyle) {
                para.setStyle("ListBullet");
                addMarkdownRuns(para, (String) item[2]);
            } else if (!isUnordered && hasNumberStyle) {
                para.setStyle("ListNumber");
                addMarkdownRuns(para, (String) item[2]);
            } else {
                // Fallback: 手动前缀
                String prefix = isUnordered ? "• " : item[1] + ". ";
                XWPFRun prefixRun = para.createRun();
                prefixRun.setText(prefix);
                prefixRun.setFontFamily(currentBodyFont);
                para.setIndentationLeft(720); // 0.5 inch
                addMarkdownRuns(para, (String) item[2]);
            }
        }
    }

    /**
     * 渲染 Markdown 表格为 XWPFTable。
     */
    private void renderTable(XWPFDocument doc, List<String[]> rows) {
        if (rows.isEmpty()) return;

        int cols = rows.get(0).length;
        XWPFTable table = doc.createTable(rows.size(), cols);

        // 设置表格样式
        tryApplyTableStyle(table);

        for (int r = 0; r < rows.size(); r++) {
            XWPFTableRow row = table.getRow(r);
            String[] cells = rows.get(r);

            for (int c = 0; c < cols; c++) {
                XWPFTableCell cell = row.getCell(c);
                if (c < cells.length) {
                    // 清空默认段落
                    if (!cell.getParagraphs().isEmpty()) {
                        cell.removeParagraph(0);
                    }
                    XWPFParagraph para = cell.addParagraph();
                    para.setSpacingAfter(0);
                    para.setSpacingBefore(0);

                    if (r == 0) {
                        // 表头行：加粗 + 可选灰底
                        XWPFRun run = para.createRun();
                        run.setBold(true);
                        run.setText(cells[c].strip());
                        run.setFontFamily(currentBodyFont);
                        applyHeaderShading(cell);
                    } else {
                        addMarkdownRuns(para, cells[c].strip());
                    }
                }
            }
        }

        // 表格后加一个空段落
        XWPFParagraph spacer = doc.createParagraph();
        spacer.setSpacingBefore(60);
    }

    /**
     * 尝试为表格应用 TableGrid 样式。
     */
    private void tryApplyTableStyle(XWPFTable table) {
        try {
            // 直接应用 TableGrid 样式（模板中预设了边框定义）
            table.setStyleID("TableGrid");
        } catch (Exception e) {
            log.debug("应用表格样式失败: {}", e.getMessage());
        }
    }

    /**
     * 为表头单元格添加灰色底纹。
     */
    private void applyHeaderShading(XWPFTableCell cell) {
        try {
            cell.setColor("D9E2F3"); // 浅蓝灰色
        } catch (Exception e) {
            log.debug("设置表头底纹失败: {}", e.getMessage());
        }
    }

    /**
     * 添加普通段落（尝试使用 Normal 样式，不再硬编码字体）。
     */
    private void addMarkdownParagraph(XWPFDocument doc, String text) {
        XWPFParagraph para = doc.createParagraph();
        // 尝试使用 Normal 样式（模板预设的首行缩进、行距等）
        XWPFStyles styles = doc.getStyles();
        if (styles != null && styles.styleExist("Normal")) {
            para.setStyle("Normal");
        }
        addMarkdownRuns(para, text);
        para.setSpacingAfter(120);
    }

    /**
     * 在段落中添加 Markdown 格式 Run（加粗、斜体、代码）。
     */
    private void addMarkdownRuns(XWPFParagraph para, String text) {
        Pattern pattern = Pattern.compile("(\\*\\*.*?\\*\\*|\\*.*?\\*|`.*?`)");
        Matcher matcher = pattern.matcher(text);
        int lastEnd = 0;

        while (matcher.find()) {
            if (matcher.start() > lastEnd) {
                XWPFRun run = para.createRun();
                run.setText(text.substring(lastEnd, matcher.start()));
                run.setFontFamily(currentBodyFont);
            }

            String part = matcher.group();
            XWPFRun run = para.createRun();
            if (part.startsWith("**") && part.endsWith("**") && part.length() > 4) {
                run.setText(part.substring(2, part.length() - 2));
                run.setBold(true);
                run.setFontFamily(currentBodyFont);
            } else if (part.startsWith("*") && part.endsWith("*") && part.length() > 2) {
                run.setText(part.substring(1, part.length() - 1));
                run.setItalic(true);
                run.setFontFamily(currentBodyFont);
            } else if (part.startsWith("`") && part.endsWith("`") && part.length() > 2) {
                run.setText(part.substring(1, part.length() - 1));
                // 代码样式：等宽字体
                run.setFontFamily("Courier New");
            } else {
                run.setText(part);
                run.setFontFamily(currentBodyFont);
            }
            lastEnd = matcher.end();
        }

        if (lastEnd < text.length()) {
            XWPFRun run = para.createRun();
            run.setText(text.substring(lastEnd));
            run.setFontFamily(currentBodyFont);
        }
    }

    // ==================== Fallback 硬编码样式 ====================

    private void addDocumentIntro(XWPFDocument doc, String projectName) {
        XWPFParagraph declaration = doc.createParagraph();
        declaration.setAlignment(ParagraphAlignment.CENTER);
        XWPFRun declRun = declaration.createRun();
        declRun.setText("内容由AI生成");
        declRun.setItalic(true);
        declRun.setFontSize(9);
        declRun.setFontFamily(currentBodyFont);

        XWPFParagraph titlePara = doc.createParagraph();
        titlePara.setAlignment(ParagraphAlignment.CENTER);
        XWPFRun titleRun = titlePara.createRun();
        titleRun.setText(projectName != null ? projectName : "投标技术文件");
        titleRun.setBold(currentHeadingBold);
        titleRun.setFontSize(16);
        titleRun.setFontFamily(currentHeadingFont);
    }

    private void initDocumentStyles(XWPFDocument doc) {
        CTStyles ctStyles = CTStyles.Factory.newInstance();

        CTStyle h1 = CTStyle.Factory.newInstance();
        h1.setStyleId("Heading1");
        h1.setType(STStyleType.PARAGRAPH);
        h1.addNewName().setVal("heading 1");
        CTRPr rpr1 = h1.addNewRPr();
        rpr1.addNewB();
        rpr1.addNewSz().setVal(BigInteger.valueOf(32));
        rpr1.addNewRFonts().setAscii(FONT_NAME);
        rpr1.addNewRFonts().setEastAsia(FONT_NAME);
        CTPPrGeneral ppr1 = h1.addNewPPr();
        ppr1.addNewSpacing().setBefore(BigInteger.valueOf(240));
        ppr1.addNewSpacing().setAfter(BigInteger.valueOf(120));
        ctStyles.addNewStyle().set(h1);

        CTStyle h2 = CTStyle.Factory.newInstance();
        h2.setStyleId("Heading2");
        h2.setType(STStyleType.PARAGRAPH);
        h2.addNewName().setVal("heading 2");
        CTRPr rpr2 = h2.addNewRPr();
        rpr2.addNewB();
        rpr2.addNewSz().setVal(BigInteger.valueOf(28));
        rpr2.addNewRFonts().setAscii(FONT_NAME);
        rpr2.addNewRFonts().setEastAsia(FONT_NAME);
        CTPPrGeneral ppr2 = h2.addNewPPr();
        ppr2.addNewSpacing().setBefore(BigInteger.valueOf(200));
        ppr2.addNewSpacing().setAfter(BigInteger.valueOf(100));
        ctStyles.addNewStyle().set(h2);

        CTStyle h3 = CTStyle.Factory.newInstance();
        h3.setStyleId("Heading3");
        h3.setType(STStyleType.PARAGRAPH);
        h3.addNewName().setVal("heading 3");
        CTRPr rpr3 = h3.addNewRPr();
        rpr3.addNewB();
        rpr3.addNewSz().setVal(BigInteger.valueOf(24));
        rpr3.addNewRFonts().setAscii(FONT_NAME);
        rpr3.addNewRFonts().setEastAsia(FONT_NAME);
        CTPPrGeneral ppr3 = h3.addNewPPr();
        ppr3.addNewSpacing().setBefore(BigInteger.valueOf(160));
        ppr3.addNewSpacing().setAfter(BigInteger.valueOf(80));
        ctStyles.addNewStyle().set(h3);

        doc.createStyles().setStyles(ctStyles);
    }

    /**
     * 根据用户配置的样式初始化文档样式。
     */
    private void initDocumentStyles(XWPFDocument doc, ExportStylesDto styles) {
        CTStyles ctStyles = CTStyles.Factory.newInstance();

        String headingFont = styles.getHeadingFont() != null ? styles.getHeadingFont() : FONT_NAME;
        String bodyFont = styles.getBodyFont() != null ? styles.getBodyFont() : FONT_NAME;
        int headingSizePt = styles.getHeadingSize() != null ? styles.getHeadingSize() : 16;
        int bodySizePt = styles.getBodySize() != null ? styles.getBodySize() : 12;
        boolean headingBold = styles.getHeadingBold() == null || styles.getHeadingBold();

        int headingSizeHalfPt = headingSizePt * 2;
        int bodySizeHalfPt = bodySizePt * 2;

        // Normal style (body text)
        CTStyle normal = CTStyle.Factory.newInstance();
        normal.setStyleId("Normal");
        normal.setType(STStyleType.PARAGRAPH);
        normal.addNewName().setVal("Normal");
        CTRPr rprNormal = normal.addNewRPr();
        rprNormal.addNewSz().setVal(BigInteger.valueOf(bodySizeHalfPt));
        rprNormal.addNewRFonts().setAscii(bodyFont);
        rprNormal.addNewRFonts().setEastAsia(bodyFont);
        ctStyles.addNewStyle().set(normal);

        // Heading styles with size progression
        int[][] headingConfigs = {
            {1, headingSizeHalfPt + 8, 240, 120},  // H1: larger, more spacing
            {2, headingSizeHalfPt + 4, 200, 100},  // H2: medium
            {3, headingSizeHalfPt, 160, 80}         // H3: base heading size
        };

        for (int[] config : headingConfigs) {
            CTStyle h = CTStyle.Factory.newInstance();
            h.setStyleId("Heading" + config[0]);
            h.setType(STStyleType.PARAGRAPH);
            h.addNewName().setVal("heading " + config[0]);
            CTRPr rpr = h.addNewRPr();
            if (headingBold) rpr.addNewB();
            rpr.addNewSz().setVal(BigInteger.valueOf(config[1]));
            rpr.addNewRFonts().setAscii(headingFont);
            rpr.addNewRFonts().setEastAsia(headingFont);
            CTPPrGeneral ppr = h.addNewPPr();
            ppr.addNewSpacing().setBefore(BigInteger.valueOf(config[2]));
            ppr.addNewSpacing().setAfter(BigInteger.valueOf(config[3]));
            ctStyles.addNewStyle().set(h);
        }

        doc.createStyles().setStyles(ctStyles);
    }

    /**
     * 应用页面设置（纸张大小和页边距）。
     */
    private void applyPageSetup(XWPFDocument doc, ExportStylesDto styles) {
        CTDocument1 ctDoc = doc.getDocument();
        CTBody body = ctDoc.getBody();
        if (body == null) body = ctDoc.addNewBody();
        CTSectPr sectPr = body.getSectPr();
        if (sectPr == null) sectPr = body.addNewSectPr();

        // Page size
        CTPageSz pageSize = sectPr.getPgSz();
        if (pageSize == null) pageSize = sectPr.addNewPgSz();

        String size = styles.getPageSize() != null ? styles.getPageSize() : "A4";
        if ("Letter".equalsIgnoreCase(size)) {
            pageSize.setW(BigInteger.valueOf(12240));
            pageSize.setH(BigInteger.valueOf(15840));
        } else {
            pageSize.setW(BigInteger.valueOf(11906));
            pageSize.setH(BigInteger.valueOf(16838));
        }

        // Page margins (in twips: 1cm = 567 twips)
        CTPageMar margins = sectPr.getPgMar();
        if (margins == null) margins = sectPr.addNewPgMar();

        String margin = styles.getMargin() != null ? styles.getMargin() : "normal";
        BigInteger top, bottom, left, right;
        switch (margin) {
            case "narrow":
                top = BigInteger.valueOf(720);    // 1.27cm
                bottom = BigInteger.valueOf(720);
                left = BigInteger.valueOf(720);
                right = BigInteger.valueOf(720);
                break;
            case "wide":
                top = BigInteger.valueOf(2880);   // 5.08cm
                bottom = BigInteger.valueOf(2880);
                left = BigInteger.valueOf(2880);
                right = BigInteger.valueOf(2880);
                break;
            default: // normal
                top = BigInteger.valueOf(1440);   // 2.54cm
                bottom = BigInteger.valueOf(1440);
                left = BigInteger.valueOf(1800);  // 3.17cm
                right = BigInteger.valueOf(1800);
                break;
        }
        margins.setTop(top);
        margins.setBottom(bottom);
        margins.setLeft(left);
        margins.setRight(right);
    }

    public record ExportResult(InputStream inputStream, Map<String, String> headers) {}
}
