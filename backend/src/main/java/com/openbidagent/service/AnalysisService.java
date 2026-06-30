package com.openbidagent.service;

import com.openbidagent.ai.AiChatService;
import com.openbidagent.ai.prompts.AnalysisPrompts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

/**
 * 标书解析服务。
 */
@Slf4j
@Service
public class AnalysisService {

    private final AiChatService aiChatService;

    public AnalysisService(AiChatService aiChatService) {
        this.aiChatService = aiChatService;
    }

    /**
     * 流式分析文档内容，通过 SseEmitter 返回。
     */
    public void streamDocumentAnalysis(SseEmitter emitter, String fileContent, String analysisType) {
        List<Map<String, String>> messages = AnalysisPrompts.buildAnalysisMessages(fileContent, analysisType);
        aiChatService.streamToEmitter(emitter, messages, 0.3);
    }
}
