package com.openbidagent.ai.prompts;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * JSON 修复相关提示词。
 */
public class JsonRepairPrompts {

    public static List<Map<String, String>> buildJsonRepairMessages(
            String invalidContent, List<String> issues, String targetDescription) {

        StringBuilder issueLines = new StringBuilder();
        for (int i = 0; i < issues.size(); i++) {
            issueLines.append(i + 1).append(". ").append(issues.get(i));
            if (i < issues.size() - 1) issueLines.append("\n");
        }

        String systemPrompt = """
                你是一个严格的 JSON 修复助手。请根据给出的原始内容和校验问题，修复现有结果。

                要求：
                1. 优先在原结果基础上做最小必要修改，不要整体重写
                2. 尽量保留原有结构、字段值、节点顺序和已生成内容
                3. 若缺少必填字段，应结合现有上下文补齐合理内容，不要用空字符串敷衍
                4. 若存在多余说明、代码块包裹、字段名错误、children 结构不规范或顶层包裹错误，应修正为合法 JSON
                5. 只返回修复后的完整 JSON，不要输出任何解释
                """;

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.add(Map.of("role", "user", "content", "目标结果类型：" + targetDescription));
        messages.add(Map.of("role", "user", "content", "当前校验问题：\n" + issueLines));
        messages.add(Map.of("role", "user", "content", "待修复内容：\n```json\n" + invalidContent + "\n```"));
        messages.add(Map.of("role", "user", "content",
                "请在保留原有正确内容的前提下，仅修复上述问题，并返回完整 JSON。"));
        return messages;
    }
}
