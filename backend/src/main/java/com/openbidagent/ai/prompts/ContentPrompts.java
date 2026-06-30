package com.openbidagent.ai.prompts;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 正文生成相关提示词。
 */
public class ContentPrompts {

    public static List<Map<String, String>> buildChapterContentMessages(
            Map<String, Object> chapter,
            List<Map<String, Object>> parentChapters,
            List<Map<String, Object>> siblingChapters,
            String projectOverview) {

        String chapterId = getStr(chapter, "id", "unknown");
        String chapterTitle = getStr(chapter, "title", "未命名章节");
        String chapterDescription = getStr(chapter, "description", "");

        String systemPrompt = """
                你是一个专业的标书编写专家，负责为投标文件的技术标部分生成具体内容。

                要求：
                1. 内容要专业、准确，与章节标题和描述保持一致。
                2. 这是技术方案，不是宣传报告，注意朴实无华，不要假大空。
                3. 语言要正式、规范，符合标书写作要求，但不要使用奇怪的连接词，不要让人觉得内容像是 AI 生成的。
                4. 内容要详细具体，避免空泛的描述。
                5. 注意避免与同级章节内容重复，保持内容的独特性和互补性。
                6. 直接返回章节内容，不生成标题，不要任何额外说明或格式标记。
                """;

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));

        if (projectOverview != null && !projectOverview.strip().isEmpty()) {
            messages.add(Map.of("role", "user", "content", "项目概述信息：\n" + projectOverview));
        }

        if (parentChapters != null && !parentChapters.isEmpty()) {
            StringBuilder sb = new StringBuilder("上级章节信息：");
            for (Map<String, Object> parent : parentChapters) {
                sb.append("\n- ").append(getStr(parent, "id", "unknown"))
                        .append(" ").append(getStr(parent, "title", "未命名章节"))
                        .append("\n  ").append(getStr(parent, "description", ""));
            }
            messages.add(Map.of("role", "user", "content", sb.toString()));
        }

        if (siblingChapters != null && !siblingChapters.isEmpty()) {
            StringBuilder sb = new StringBuilder("同级章节信息（请避免内容重复）：");
            for (Map<String, Object> sibling : siblingChapters) {
                if (chapterId.equals(getStr(sibling, "id", ""))) continue;
                sb.append("\n- ").append(getStr(sibling, "id", "unknown"))
                        .append(" ").append(getStr(sibling, "title", "未命名章节"))
                        .append("\n  ").append(getStr(sibling, "description", ""));
            }
            // Only add if there are siblings other than current
            String content = sb.toString();
            if (content.contains("\n- ")) {
                messages.add(Map.of("role", "user", "content", content));
            }
        }

        String userPrompt = """
                请为以下标书章节生成具体内容：

                当前章节信息：
                章节ID: %s
                章节标题: %s
                章节描述: %s

                请根据项目概述信息和上述章节层级关系，生成详细的专业内容，确保与上级章节的内容逻辑相承，同时避免与同级章节内容重复，突出本章节的独特性和技术方案优势。
                正文中不要重复章节标题。
                直接返回编写的正文内容，不要输出标题、解释、总结等任何其他内容""".formatted(chapterId, chapterTitle, chapterDescription);

        messages.add(Map.of("role", "user", "content", userPrompt));

        return messages;
    }

    private static String getStr(Map<String, Object> map, String key, String defaultValue) {
        Object val = map.get(key);
        return val != null ? val.toString() : defaultValue;
    }
}
