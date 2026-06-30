package com.openbidagent.ai;

import com.openbidagent.ai.prompts.JsonRepairPrompts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * JSON 自动修复服务。
 */
@Slf4j
@Component
public class JsonRepairService {

    /**
     * 基于 AI 修复无效 JSON 内容。
     *
     * @param aiChatService  AI 聊天服务
     * @param invalidContent 原始无效内容
     * @param issues         校验问题列表
     * @param targetDescription 目标描述
     * @param temperature    温度
     * @return 修复后的 JSON 字符串
     */
    public String repairJson(
            AiChatService aiChatService,
            String invalidContent,
            List<String> issues,
            String targetDescription,
            double temperature) {

        List<Map<String, String>> repairMessages = JsonRepairPrompts.buildJsonRepairMessages(
                invalidContent, issues, targetDescription);

        return aiChatService.collectChat(repairMessages, temperature);
    }
}
