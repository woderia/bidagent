package com.openbidagent.service;

import com.openbidagent.ai.AiChatService;
import com.openbidagent.ai.prompts.ExpandPrompts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 标书扩写服务 - 从已有技术方案中提取旧目录。
 */
@Slf4j
@Service
public class ExpandService {

    private final AiChatService aiChatService;

    public ExpandService(AiChatService aiChatService) {
        this.aiChatService = aiChatService;
    }

    /**
     * 从已有技术方案中提取目录结构。
     */
    public Map<String, Object> generateExpandOutline(String fileContent) {
        List<Map<String, String>> messages = ExpandPrompts.buildExpandOutlineMessages(fileContent);

        return aiChatService.collectJsonResponse(
                messages,
                0.7,
                this::validateOutlineResponse,
                null,
                "扩写目录",
                "模型返回的目录数据格式无效"
        );
    }

    private void validateOutlineResponse(Map<String, Object> payload) {
        Object outline = payload.get("outline");
        if (outline == null) {
            throw new RuntimeException("目录不能为空");
        }
        if (!(outline instanceof List)) {
            throw new RuntimeException("outline 必须是数组");
        }
        if (((List<?>) outline).isEmpty()) {
            throw new RuntimeException("目录不能为空");
        }
    }
}
