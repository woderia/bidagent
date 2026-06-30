package com.openbidagent.service;

import com.openbidagent.model.dto.OutlineItem;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 目录文件解析服务 — 纯确定性解析，无 AI 依赖。
 * <p>
 * 支持 .docx 和 .md 两种格式。
 * <ul>
 *   <li>.docx：三级 fallback — 标题样式 → 编号模式 → 粗体/大字号启发式</li>
 *   <li>.md：ATX 标题（# / ## / ###）+ 编号模式 fallback</li>
 * </ul>
 */
@Slf4j
@Service
public class OutlineFileParserService {

    /**
     * 匹配编号模式：1、1.1、1.1.1 等，后接分隔符（. 、、空格等）和标题文字。
     * <p>示例：{@code 1.1.1 项目背景} → numbering=1.1.1, title=项目背景</p>
     */
    private static final Pattern NUMBERING_PATTERN =
            Pattern.compile("^(\\d+(?:\\.\\d+)*)[.、\\s]+(.+)$");

    /**
     * Word 标题样式名 → 层级映射（覆盖英文、中文、TOC 样式）。
     */
    private static final Map<String, Integer> HEADING_STYLE_MAP = new HashMap<>();

    static {
        for (int i = 1; i <= 6; i++) {
            HEADING_STYLE_MAP.put("Heading" + i, i);
            HEADING_STYLE_MAP.put("heading " + i, i);
            HEADING_STYLE_MAP.put("heading" + i, i);
            HEADING_STYLE_MAP.put("标题" + i, i);
            HEADING_STYLE_MAP.put("标题 " + i, i);
            HEADING_STYLE_MAP.put("toc " + i, i);
            HEADING_STYLE_MAP.put("toc" + i, i);
        }
    }

    /** 扁平化的标题条目，用于中间表示。 */
    private record FlatHeading(int level, String title, String numbering) {}

    // ──────────────────────────── 入口 ────────────────────────────

    /**
     * 解析上传的目录文件。
     *
     * @param file .docx 或 .md 文件
     * @return 层级 OutlineItem 树
     */
    public List<OutlineItem> parseOutlineFile(MultipartFile file) throws Exception {
        String filename = file.getOriginalFilename();
        if (filename == null || filename.isBlank()) {
            throw new RuntimeException("文件名不能为空");
        }

        String lowerName = filename.toLowerCase();
        Path tempFile = Files.createTempFile("outline_", "_" + lowerName);
        try {
            file.transferTo(tempFile.toFile());

            List<FlatHeading> headings;
            if (lowerName.endsWith(".docx")) {
                headings = parseDocx(tempFile);
            } else if (lowerName.endsWith(".md")) {
                headings = parseMarkdown(tempFile);
            } else {
                throw new RuntimeException("不支持的文件类型，仅支持 .docx 和 .md");
            }

            if (headings.isEmpty()) {
                throw new RuntimeException("未能从文件中解析出任何目录结构");
            }

            List<OutlineItem> tree = buildTree(headings);
            cleanEmptyChildren(tree);
            return tree;
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    // ──────────────────────── DOCX 解析 ────────────────────────

    /**
     * 解析 .docx 文件，三级 fallback 策略：
     * <ol>
     *   <li>检测 Word 标题样式（Heading1-6、标题1-6、heading 1-6、toc1-6）</li>
     *   <li>检测编号模式（1→L1, 1.1→L2, 1.1.1→L3）</li>
     *   <li>粗体 / 大字号启发式检测</li>
     * </ol>
     */
    private List<FlatHeading> parseDocx(Path path) throws Exception {
        try (FileInputStream fis = new FileInputStream(path.toFile());
             XWPFDocument doc = new XWPFDocument(fis)) {

            List<XWPFParagraph> paragraphs = doc.getParagraphs();

            // ── Step 1: 扫描是否存在标题样式 ──
            boolean hasHeadingStyles = false;
            for (XWPFParagraph p : paragraphs) {
                if (getHeadingLevelFromStyle(p) > 0) {
                    hasHeadingStyles = true;
                    break;
                }
            }

            List<FlatHeading> headings = new ArrayList<>();

            if (hasHeadingStyles) {
                // ── 策略 A：按标题样式解析 ──
                for (XWPFParagraph p : paragraphs) {
                    int level = getHeadingLevelFromStyle(p);
                    if (level > 0) {
                        String text = p.getText().strip();
                        if (!text.isEmpty()) {
                            String numbering = extractNumbering(text);
                            String title = numbering != null
                                    ? text.substring(text.indexOf(numbering) + numbering.length())
                                        .replaceFirst("^[.、\\s]+", "").strip()
                                    : text;
                            headings.add(new FlatHeading(level, title, numbering));
                        }
                    }
                }
                log.debug("DOCX 标题样式解析：发现 {} 个标题", headings.size());
            }

            // ── 策略 B：如果样式未产出结果，尝试编号 + 粗体 ──
            if (headings.isEmpty()) {
                headings = parseDocxByNumberingAndBold(paragraphs);
            }

            return headings;
        }
    }

    /**
     * 通过编号模式和粗体/字号启发式来检测标题。
     */
    private List<FlatHeading> parseDocxByNumberingAndBold(List<XWPFParagraph> paragraphs) {
        List<FlatHeading> headings = new ArrayList<>();

        for (XWPFParagraph p : paragraphs) {
            String text = p.getText().strip();
            if (text.isEmpty()) continue;

            // 尝试编号模式
            String numbering = extractNumbering(text);
            if (numbering != null) {
                int level = Math.min(numbering.split("\\.").length, 6);
                String title = text.substring(text.indexOf(numbering) + numbering.length())
                        .replaceFirst("^[.、\\s]+", "").strip();
                headings.add(new FlatHeading(level, title, numbering));
                continue;
            }

            // 粗体 / 大字号启发式
            int boldLevel = detectBoldOrLargeHeading(p);
            if (boldLevel > 0) {
                headings.add(new FlatHeading(boldLevel, text, null));
            }
        }

        log.debug("DOCX 编号/粗体解析：发现 {} 个标题", headings.size());
        return headings;
    }

    /**
     * 从段落样式中获取标题层级（0 表示非标题样式）。
     */
    private int getHeadingLevelFromStyle(XWPFParagraph paragraph) {
        String style = paragraph.getStyle();
        if (style == null || style.isBlank()) return 0;

        Integer level = HEADING_STYLE_MAP.get(style);
        return level != null ? level : 0;
    }

    /**
     * 检测段落是否为粗体/大字号标题，返回估算层级（0 表示非标题）。
     * <p>
     * 判断逻辑：段落首个 run 为粗体且字号 ≥ 14pt → 粗体字号决定层级。
     * </p>
     */
    private int detectBoldOrLargeHeading(XWPFParagraph paragraph) {
        List<XWPFRun> runs = paragraph.getRuns();
        if (runs == null || runs.isEmpty()) return 0;

        XWPFRun firstRun = runs.get(0);
        boolean isBold = firstRun.isBold();
        Double fontSize = firstRun.getFontSizeAsDouble();

        if (!isBold) return 0;

        // getFontSizeAsDouble 返回字号（pt），null 表示未设置
        if (fontSize == null) {
            // 无字号信息但有粗体，默认为低层级标题
            return 3;
        }

        double ptSize = fontSize;

        if (ptSize >= 18) return 1;      // ≥ 18pt → H1
        if (ptSize >= 16) return 2;      // ≥ 16pt → H2
        if (ptSize >= 14) return 3;      // ≥ 14pt → H3
        return 0;                         // < 14pt 不视为标题
    }

    // ─────────────────────── Markdown 解析 ───────────────────────

    /**
     * 解析 Markdown 文件，逐行检测 ATX 标题和编号模式。
     */
    private List<FlatHeading> parseMarkdown(Path path) throws Exception {
        List<String> lines = Files.readAllLines(path);
        List<FlatHeading> headings = new ArrayList<>();

        for (String rawLine : lines) {
            String line = rawLine.strip();
            if (line.isEmpty()) continue;

            // ── ATX 标题：# / ## / ### 等 ──
            if (line.startsWith("#")) {
                int level = 0;
                while (level < line.length() && level < 6 && line.charAt(level) == '#') {
                    level++;
                }
                if (level > 0 && level < line.length() && line.charAt(level) == ' ') {
                    String title = line.substring(level).strip();
                    if (!title.isEmpty()) {
                        String numbering = extractNumbering(title);
                        headings.add(new FlatHeading(level, title, numbering));
                    }
                    continue;
                }
            }

            // ── 编号模式 fallback ──
            String numbering = extractNumbering(line);
            if (numbering != null) {
                int level = Math.min(numbering.split("\\.").length, 6);
                String title = line.substring(line.indexOf(numbering) + numbering.length())
                        .replaceFirst("^[.、\\s]+", "").strip();
                if (!title.isEmpty()) {
                    headings.add(new FlatHeading(level, title, numbering));
                }
            }
        }

        log.debug("Markdown 解析：发现 {} 个标题", headings.size());
        return headings;
    }

    // ──────────────────── 树构建 & 工具方法 ────────────────────

    /**
     * 从编号字符串中提取编号部分（如 "1.1.1 标题" → "1.1.1"），无编号返回 null。
     */
    private String extractNumbering(String text) {
        Matcher matcher = NUMBERING_PATTERN.matcher(text);
        if (matcher.matches()) {
            return matcher.group(1);
        }
        return null;
    }

    /**
     * 栈式算法：将扁平 (level, title) 列表构建为层级 OutlineItem 树。
     * <p>
     * 栈中维护当前路径上的节点。遇到更深层级时入栈（成为栈顶的子节点），
     * 遇到同级或更浅层级时弹栈至合适位置。
     * </p>
     */
    private List<OutlineItem> buildTree(List<FlatHeading> headings) {
        List<OutlineItem> roots = new ArrayList<>();
        Deque<OutlineItem> stack = new ArrayDeque<>();

        // 用于生成连续编号 ID 的计数器（按层级深度）
        int[] counters = new int[7]; // index 1-6

        for (FlatHeading h : headings) {
            // 生成层级编号 ID
            counters[h.level]++;
            // 重置更深层级的计数器
            for (int i = h.level + 1; i <= 6; i++) {
                counters[i] = 0;
            }
            StringBuilder idBuilder = new StringBuilder();
            for (int i = 1; i <= h.level; i++) {
                if (counters[i] > 0) {
                    if (idBuilder.length() > 0) idBuilder.append('.');
                    idBuilder.append(counters[i]);
                }
            }
            String id = idBuilder.length() > 0 ? idBuilder.toString() : String.valueOf(h.level);

            OutlineItem item = new OutlineItem();
            item.setId(id);
            item.setTitle(h.title);

            // 弹栈直到找到层级比当前浅的父节点
            while (!stack.isEmpty()) {
                OutlineItem top = stack.peek();
                if (getDepth(top) >= h.level) {
                    stack.pop();
                } else {
                    break;
                }
            }

            if (stack.isEmpty()) {
                roots.add(item);
            } else {
                OutlineItem parent = stack.peek();
                if (parent.getChildren() == null) {
                    parent.setChildren(new ArrayList<>());
                }
                parent.getChildren().add(item);
            }

            stack.push(item);
        }

        return roots;
    }

    /**
     * 获取 OutlineItem 的深度（通过 ID 中的点数 + 1）。
     */
    private int getDepth(OutlineItem item) {
        if (item.getId() == null) return 1;
        return (int) item.getId().chars().filter(c -> c == '.').count() + 1;
    }

    /**
     * 递归清除空 children 列表（匹配 JSON 约定：省略而非 []）。
     */
    private void cleanEmptyChildren(List<OutlineItem> items) {
        if (items == null) return;
        for (OutlineItem item : items) {
            if (item.getChildren() != null) {
                if (item.getChildren().isEmpty()) {
                    item.setChildren(null);
                } else {
                    cleanEmptyChildren(item.getChildren());
                }
            }
        }
    }
}
