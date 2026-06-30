package com.openbidagent.ai.prompts;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 目录生成相关提示词。
 */
public class OutlinePrompts {

    private static String buildOutlineSystemPrompt() {
        return """
                你是一个专业的标书编写专家。根据提供的项目概述和技术评分要求，生成投标文件中技术标部分的目录结构。
                如果用户提供了自己编写的目录，你要保证目录满足技术评分要求，并充分结合用户自己编写的目录。

                要求：
                1. 目录结构要全面覆盖技术标的所有必要章节
                2. 章节名称要专业、准确，符合投标文件规范
                3. 一级目录名称要与技术评分要求中的章节名称一致；如果技术评分要求中没有明确章节名称，则结合内容总结一级目录名称
                4. 一共包括三级目录
                5. 返回标准 JSON 格式，包含章节编号、标题、描述和子章节
                6. 除了 JSON 结果外，不要输出任何其他内容

                JSON 格式要求：
                {
                  "outline": [
                    {
                      "id": "1",
                      "title": "",
                      "description": "",
                      "children": [
                        {
                          "id": "1.1",
                          "title": "",
                          "description": "",
                          "children": [
                            {
                              "id": "1.1.1",
                              "title": "",
                              "description": ""
                            }
                          ]
                        }
                      ]
                    }
                  ]
                }
                """;
    }

    private static String buildTopLevelOutlineSystemPrompt() {
        return """
                你是一个专业的标书编写专家。根据提供的项目概述和技术评分要求，生成投标文件中技术标部分的一级目录结构。
                如果用户提供了自己编写的目录，你要保证一级目录满足技术评分要求，并充分结合用户自己编写的目录。

                要求：
                1. 只生成一级目录，不要生成二级和三级目录
                2. 一级目录名称要专业、准确，符合投标文件规范
                3. 一级目录名称要尽量与技术评分要求中的章节名称一致；如果技术评分要求中没有明确章节名称，则结合内容总结一级目录名称
                4. 返回标准 JSON 格式，使用 outline 字段，每个一级目录必须包含 id、title、description
                5. 除了 JSON 结果外，不要输出任何其他内容

                JSON 格式要求：
                {
                  "outline": [
                    {
                      "id": "1",
                      "title": "",
                      "description": ""
                    }
                  ]
                }
                """;
    }

    private static String formatRevisionSuggestions(List<String> suggestions) {
        if (suggestions == null || suggestions.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("\n\n本轮修正建议：\n");
        for (int i = 0; i < suggestions.size(); i++) {
            sb.append(i + 1).append(". ").append(suggestions.get(i)).append("\n");
        }
        return sb.toString();
    }

    // --- 完整目录生成 ---

    public static List<Map<String, String>> generateOutlinePrompt(String overview, String requirements, List<String> suggestions) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", buildOutlineSystemPrompt()));
        messages.add(Map.of("role", "user", "content", "项目概述：\n" + overview));
        messages.add(Map.of("role", "user", "content", "技术评分要求：\n" + requirements));
        messages.add(Map.of("role", "user", "content",
                "请生成完整的技术标目录结构，确保覆盖所有技术评分要点。" + formatRevisionSuggestions(suggestions)));
        return messages;
    }

    public static List<Map<String, String>> generateOutlineWithOldPrompt(String overview, String requirements, String oldOutline, List<String> suggestions) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", buildOutlineSystemPrompt()));
        messages.add(Map.of("role", "user", "content", "项目概述：\n" + overview));
        messages.add(Map.of("role", "user", "content", "技术评分要求：\n" + requirements));
        messages.add(Map.of("role", "user", "content", "用户自己编写的目录：\n" + (oldOutline != null ? oldOutline : "")));
        messages.add(Map.of("role", "user", "content",
                "请在满足技术评分要求的前提下，充分结合用户自己编写的目录，生成完整的技术标目录结构。" + formatRevisionSuggestions(suggestions)));
        return messages;
    }

    // --- 一级目录生成 ---

    public static List<Map<String, String>> generateTopLevelOutlinePrompt(String overview, String requirements, List<String> suggestions) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", buildTopLevelOutlineSystemPrompt()));
        messages.add(Map.of("role", "user", "content", "项目概述：\n" + overview));
        messages.add(Map.of("role", "user", "content", "技术评分要求：\n" + requirements));
        messages.add(Map.of("role", "user", "content",
                "请仅生成一级目录列表，不要生成二级和三级目录。返回的 JSON 仍然使用 outline 字段，每个一级目录都必须包含 id、title、description。"
                        + formatRevisionSuggestions(suggestions)));
        return messages;
    }

    public static List<Map<String, String>> generateTopLevelOutlineWithOldPrompt(String overview, String requirements, String oldOutline, List<String> suggestions) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", buildTopLevelOutlineSystemPrompt()));
        messages.add(Map.of("role", "user", "content", "项目概述：\n" + overview));
        messages.add(Map.of("role", "user", "content", "技术评分要求：\n" + requirements));
        messages.add(Map.of("role", "user", "content", "用户自己编写的目录：\n" + (oldOutline != null ? oldOutline : "")));
        messages.add(Map.of("role", "user", "content",
                "请在满足技术评分要求的前提下，充分结合用户自己编写的目录，仅生成一级目录，不要生成二级和三级目录。返回的 JSON 使用 outline 字段，每个一级目录都必须包含 id、title、description。"
                        + formatRevisionSuggestions(suggestions)));
        return messages;
    }

    // --- 技术评分大类提取 (ALIGNED 模式) ---

    public static List<Map<String, String>> extractRequirementGroupsMessages(String requirements, List<String> suggestions) {
        String systemPrompt = """
                你是一个专业的招标文件分析专家。请从技术评分要求中提取适合作为技术标一级目录的评分大类。

                要求：
                1. 只提取技术评分大类，不要提取商务、报价、资质、售后服务等非技术类条目
                2. 每个大类都必须适合作为技术标一级目录标题，标题要专业、简洁、完整
                3. 同一大类下的细项、子项、分值说明、评分标准要归入 detail_points，不要拆成多个一级目录
                4. requirement_id 必须唯一，使用 R1、R2、R3 这种格式
                5. description 需要概括该大类关注的核心内容
                6. detail_points 中保留该大类下的关键评分细项，使用简洁短句
                7. 只返回 JSON，格式必须为 {"groups": [...]}，不要输出任何其他内容

                JSON 格式要求：
                {
                  "groups": [
                    {
                      "requirement_id": "R1",
                      "title": "",
                      "description": "",
                      "detail_points": ["", ""]
                    }
                  ]
                }
                """;

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.add(Map.of("role", "user", "content", "技术评分要求：\n" + requirements));
        messages.add(Map.of("role", "user", "content",
                "请提取所有适合作为技术标一级目录的技术评分大类，保持顺序稳定，并把每个大类下的评分细项归入 detail_points。"
                        + formatRevisionSuggestions(suggestions)));
        return messages;
    }

    // --- ALIGNED 模式子目录生成 ---

    public static List<Map<String, String>> generateAlignedChildrenOutlinePrompt(
            String overview, String requirements,
            Map<String, Object> parentItem, Map<String, Object> requirementGroup,
            List<String> suggestions) {

        String parentId = getString(parentItem, "id", "1");
        String parentTitle = getString(parentItem, "title", "未命名一级目录");
        String parentDescription = getString(parentItem, "description", "");
        String requirementId = getString(requirementGroup, "requirement_id", "R1");
        @SuppressWarnings("unchecked")
        List<String> detailPoints = (List<String>) requirementGroup.getOrDefault("detail_points", List.of());
        String detailLines = detailPoints.stream()
                .filter(p -> p != null && !p.strip().isEmpty())
                .map(p -> "- " + p)
                .reduce((a, b) -> a + "\n" + b)
                .orElse("- 未提供明确细项，请根据评分大类描述合理展开");

        String systemPrompt = """
                你是一个专业的标书编写专家。请围绕指定的技术评分大类，为已经固定好的一级目录生成二级和三级目录。

                要求：
                1. 一级目录标题和顺序已经固定，不能修改、重命名、合并或删除一级目录
                2. 只输出当前一级目录下的二级和三级目录，不要重复输出一级目录本身
                3. 二级和三级目录要覆盖当前技术评分大类及其细项，不能越界写入其他评分大类内容
                4. 返回标准 JSON，格式为 {"children": [...]}，children 中只能包含当前一级目录的直接子目录
                5. 每个节点必须包含 id、title、description，三级目录继续使用 children 字段
                6. 章节编号必须以给定的一级目录编号为前缀，例如父级是 2，则二级目录编号从 2.1 开始，三级目录编号从 2.1.1 开始
                7. 除了 JSON 结果外，不要输出任何其他内容
                """;

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.add(Map.of("role", "user", "content", "项目概述：\n" + overview));
        messages.add(Map.of("role", "user", "content", "技术评分要求原文：\n" + requirements));
        messages.add(Map.of("role", "user", "content",
                "当前固定一级目录：\n编号：" + parentId + "\n标题：" + parentTitle + "\n描述：" + parentDescription));
        messages.add(Map.of("role", "user", "content",
                "当前对应的技术评分大类：\nrequirement_id：" + requirementId
                        + "\n标题：" + getString(requirementGroup, "title", "")
                        + "\n描述：" + getString(requirementGroup, "description", "")
                        + "\n细项：\n" + detailLines));
        messages.add(Map.of("role", "user", "content",
                "请仅生成该一级目录下的二级、三级目录，一级目录标题必须保持为当前给定标题，返回格式必须是 {\"children\": [...]}。"
                        + formatRevisionSuggestions(suggestions)));
        return messages;
    }

    public static List<Map<String, String>> generateAlignedChildrenOutlineWithOldPrompt(
            String overview, String requirements,
            Map<String, Object> parentItem, Map<String, Object> requirementGroup,
            String oldOutline, List<String> suggestions) {

        List<Map<String, String>> messages = generateAlignedChildrenOutlinePrompt(
                overview, requirements, parentItem, requirementGroup, suggestions);
        // Insert old outline reference at position 5
        messages.add(5, Map.of("role", "user", "content",
                "用户自己编写的目录参考：\n" + (oldOutline != null ? oldOutline : "")));
        // Replace last message
        messages.set(messages.size() - 1, Map.of("role", "user", "content",
                "请在覆盖当前技术评分大类细项的前提下，参考用户目录优化当前一级目录下的二级、三级目录，但不得修改当前一级目录标题，返回格式必须是 {\"children\": [...]}。"
                        + formatRevisionSuggestions(suggestions)));
        return messages;
    }

    // --- FREE 模式子目录生成 ---

    public static List<Map<String, String>> generateChildrenOutlinePrompt(
            String overview, String requirements,
            Map<String, Object> parentItem, List<String> suggestions) {

        String parentId = getString(parentItem, "id", "1");
        String parentTitle = getString(parentItem, "title", "未命名一级目录");
        String parentDescription = getString(parentItem, "description", "");

        String systemPrompt = """
                你是一个专业的标书编写专家。请围绕指定的一级目录，生成其下属的二级目录和三级目录。

                要求：
                1. 只输出当前一级目录下的二级和三级目录，不要重复输出一级目录本身
                2. 返回标准 JSON，格式为 {"children": [...]}
                3. children 中只能包含当前一级目录的直接子目录，每个节点必须包含 id、title、description
                4. 二级目录下如有三级目录，同样使用 children 字段
                5. 章节编号必须以给定的一级目录编号为前缀，例如父级是 2，则二级目录编号从 2.1 开始，三级目录编号从 2.1.1 开始
                6. 除了 JSON 结果外，不要输出任何其他内容
                """;

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.add(Map.of("role", "user", "content", "项目概述：\n" + overview));
        messages.add(Map.of("role", "user", "content", "技术评分要求：\n" + requirements));
        messages.add(Map.of("role", "user", "content",
                "当前一级目录：\n编号：" + parentId + "\n标题：" + parentTitle + "\n描述：" + parentDescription));
        messages.add(Map.of("role", "user", "content",
                "请仅生成该一级目录下的二级、三级目录，返回格式必须是 {\"children\": [...]}。"
                        + formatRevisionSuggestions(suggestions)));
        return messages;
    }

    public static List<Map<String, String>> generateChildrenOutlineWithOldPrompt(
            String overview, String requirements,
            Map<String, Object> parentItem, String oldOutline, List<String> suggestions) {

        List<Map<String, String>> messages = generateChildrenOutlinePrompt(
                overview, requirements, parentItem, suggestions);
        messages.add(4, Map.of("role", "user", "content",
                "用户自己编写的目录：\n" + (oldOutline != null ? oldOutline : "")));
        messages.set(messages.size() - 1, Map.of("role", "user", "content",
                "请在满足技术评分要求的前提下，充分结合用户自己编写的目录，仅生成该一级目录下的二级、三级目录，返回格式必须是 {\"children\": [...]}。"
                        + formatRevisionSuggestions(suggestions)));
        return messages;
    }

    // --- 目录审核 ---

    public static List<Map<String, String>> reviewOutlineMessages(
            String overview, String requirements, String outlineJson) {

        String systemPrompt = """
                你是一个严格的招标文件目录审核专家。请审核目录是否符合项目概述和技术评分要求。

                要求：
                1. 重点检查目录是否完整覆盖技术评分要点
                2. 检查一级目录名称是否专业、准确，是否尽量与评分项原文保持一致
                3. 检查目录层级是否清晰，是否达到三级目录要求，是否存在明显遗漏、错位、重复或不合理章节
                4. 只返回 JSON，格式为：{"passed": true, "suggestions": []}
                5. 若不通过，suggestions 中必须给出具体、可执行的修改建议
                6. 除了 JSON 外，不要输出任何其他内容
                """;

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.add(Map.of("role", "user", "content", "项目概述：\n" + overview));
        messages.add(Map.of("role", "user", "content", "技术评分要求：\n" + requirements));
        messages.add(Map.of("role", "user", "content", "待审核目录 JSON：\n" + outlineJson));
        messages.add(Map.of("role", "user", "content",
                "请判断该目录是否满足要求。若满足则返回 passed=true；若不满足则返回 passed=false，并给出具体修改建议。"));
        return messages;
    }

    public static List<Map<String, String>> reviewAlignedOutlineMessages(
            String overview, String requirements, String groupsJson, String outlineJson) {

        String systemPrompt = """
                你是一个严格的招标文件目录审核专家。请审核目录是否与技术评分大类一一对应，并判断二三级目录是否覆盖各评分大类的细项。

                要求：
                1. 一级目录必须与提供的技术评分大类一一对应，数量一致、顺序一致、标题必须完全一致
                2. 不允许缺失技术评分大类，也不允许新增、合并、改写一级目录
                3. 二级和三级目录要围绕各自对应的技术评分大类与细项展开，避免错位、遗漏和明显重复
                4. 检查完整目录是否层级清晰，整体是否达到三级目录要求
                5. 只返回 JSON，格式为：{"passed": true, "suggestions": []}
                6. 若不通过，suggestions 中必须给出具体、可执行的修改建议，重点说明哪个评分大类覆盖不足或结构不合理
                7. 除了 JSON 外，不要输出任何其他内容
                """;

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.add(Map.of("role", "user", "content", "项目概述：\n" + overview));
        messages.add(Map.of("role", "user", "content", "技术评分要求：\n" + requirements));
        messages.add(Map.of("role", "user", "content", "技术评分大类 JSON：\n" + groupsJson));
        messages.add(Map.of("role", "user", "content", "待审核目录 JSON：\n" + outlineJson));
        messages.add(Map.of("role", "user", "content",
                "请判断该目录是否满足一一对应要求。若满足则返回 passed=true；若不满足则返回 passed=false，并给出具体修改建议。"));
        return messages;
    }

    // --- Utility ---

    private static String getString(Map<String, Object> map, String key, String defaultValue) {
        Object val = map.get(key);
        return val != null ? val.toString() : defaultValue;
    }
}
