package com.openbidagent.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openbidagent.exception.AppException;
import com.openbidagent.model.dto.ModelConfigDto;
import com.openbidagent.service.ModelConfigManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import com.openbidagent.sse.SseHelper;
import reactor.core.publisher.Flux;

import java.util.*;
import java.util.function.Consumer;

/**
 * Spring AI 封装，支持动态模型切换、流式和非流式调用、JSON 校验与修复。
 */
@Slf4j
@Component
public class AiChatService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final ModelConfigManager modelConfigManager;
    private final JsonRepairService jsonRepairService;

    public AiChatService(ModelConfigManager modelConfigManager, JsonRepairService jsonRepairService) {
        this.modelConfigManager = modelConfigManager;
        this.jsonRepairService = jsonRepairService;
    }

    /**
     * 根据默认 TEXT 类型模型配置创建 ChatModel 实例。
     */
    public ChatModel createChatModel() {
        ModelConfigDto config = modelConfigManager.getDefaultByType("TEXT");
        String apiKey = config.getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new AppException("请先配置API密钥", 400);
        }
        String baseUrl = config.getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://api.openai.com";
        }

        return buildChatModel(apiKey, baseUrl);
    }

    /**
     * 根据指定配置创建 ChatModel 实例。
     */
    public ChatModel createChatModel(String apiKey, String baseUrl) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new AppException("请先配置API密钥", 400);
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://api.openai.com";
        }
        return buildChatModel(apiKey, baseUrl);
    }

    /**
     * 内部方法：使用 builder 模式构建 ChatModel。
     */
    private ChatModel buildChatModel(String apiKey, String baseUrl) {
        OpenAiApi openAiApi = OpenAiApi.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .build();
        return OpenAiChatModel.builder()
                .openAiApi(openAiApi)
                .build();
    }

    /**
     * 获取默认 TEXT 类型模型的名称。
     */
    public String getModelName() {
        ModelConfigDto config = modelConfigManager.getDefaultByType("TEXT");
        return config.getModelName();
    }

    /**
     * 构建 Spring AI Message 列表。
     */
    public static List<Message> buildMessages(List<Map<String, String>> rawMessages) {
        List<Message> messages = new ArrayList<>();
        for (Map<String, String> msg : rawMessages) {
            String role = msg.get("role");
            String content = msg.get("content");
            switch (role) {
                case "system" -> messages.add(new SystemMessage(content));
                case "user" -> messages.add(new UserMessage(content));
                case "assistant" -> messages.add(new AssistantMessage(content));
            }
        }
        return messages;
    }

    /**
     * 流式调用聊天接口，逐块返回文本。
     */
    public Flux<String> streamChat(List<Map<String, String>> rawMessages, double temperature) {
        ChatModel chatModel = createChatModel();
        String modelName = getModelName();
        List<Message> messages = buildMessages(rawMessages);

        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(modelName)
                .temperature(temperature)
                .build();

        Prompt prompt = new Prompt(messages, options);

        return chatModel.stream(prompt)
                .filter(response -> response.getResult() != null
                        && response.getResult().getOutput() != null
                        && response.getResult().getOutput().getText() != null)
                .map(response -> response.getResult().getOutput().getText());
    }

    /**
     * 流式调用并通过 SseEmitter 发送 chunk 事件。
     */
    public void streamToEmitter(SseEmitter emitter, List<Map<String, String>> rawMessages, double temperature) {
        try {
            Flux<String> flux = streamChat(rawMessages, temperature);
            flux.doOnNext(chunk -> SseHelper.safeSendChunk(emitter, chunk))
                    .doOnError(error -> {
                        log.error("流式调用失败: {}", error.getMessage());
                        SseHelper.safeSendError(emitter, "模型调用失败: " + error.getMessage());
                        SseHelper.safeSendDone(emitter);
                    })
                    .doOnComplete(() -> SseHelper.safeSendDone(emitter))
                    .blockLast();
        } catch (AppException e) {
            SseHelper.safeSendError(emitter, e.getMessage());
            SseHelper.safeSendDone(emitter);
        } catch (Exception e) {
            log.error("流式调用异常", e);
            SseHelper.safeSendError(emitter, "模型调用失败: " + e.getMessage());
            SseHelper.safeSendDone(emitter);
        }
    }

    /**
     * 收集流式输出为完整文本。
     */
    public String collectChat(List<Map<String, String>> rawMessages, double temperature) {
        Flux<String> flux = streamChat(rawMessages, temperature);
        StringBuilder sb = new StringBuilder();
        flux.doOnNext(sb::append).blockLast();
        return sb.toString();
    }

    /**
     * 收集并校验 JSON 响应（含重试 + 修复）。
     */
    public Map<String, Object> collectJsonResponse(
            List<Map<String, String>> rawMessages,
            double temperature,
            Consumer<Map<String, Object>> validator,
            Consumer<String> progressCallback,
            String progressLabel,
            String failureMessage) {

        int maxRetries = 2;
        int totalAttempts = maxRetries + 1;
        Exception lastException = null;

        for (int attempt = 0; attempt < totalAttempts; attempt++) {
            String content;
            try {
                content = collectChat(rawMessages, temperature);
            } catch (AppException e) {
                throw e;
            } catch (Exception e) {
                throw new AppException("模型调用失败: " + e.getMessage(), 502);
            }

            try {
                Map<String, Object> normalized = normalizeJsonResponse(content);
                if (validator != null) {
                    validator.accept(normalized);
                }
                return normalized;
            } catch (Exception e) {
                List<String> issues = formatJsonIssues(e);
                log.warn("模型返回非法JSON，第{}/{}次尝试: {}；问题: {}", attempt + 1, totalAttempts,
                        truncate(content, 500), String.join(" | ", issues));
                lastException = e;

                // 尝试修复
                try {
                    emitProgress(progressCallback,
                            progressLabel + "格式校验失败，正在基于当前结果进行过修复。");
                    String repairedContent = jsonRepairService.repairJson(
                            this, content, issues, progressLabel, temperature);
                    Map<String, Object> normalized = normalizeJsonResponse(repairedContent);
                    if (validator != null) {
                        validator.accept(normalized);
                    }
                    return normalized;
                } catch (Exception repairError) {
                    log.warn("JSON修复后仍校验失败，第{}/{}次尝试: {}", attempt + 1, totalAttempts,
                            repairError.getMessage());
                    lastException = repairError;
                }

                if (attempt < maxRetries) {
                    emitProgress(progressCallback,
                            progressLabel + "第" + (attempt + 1) + "/" + totalAttempts + "次校验失败，正在重试。");
                }
            }
        }

        emitProgress(progressCallback, progressLabel + "连续" + totalAttempts + "次校验失败。");
        throw new AppException(failureMessage, 502);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> normalizeJsonResponse(String content) throws JsonProcessingException {
        String jsonContent = extractJsonContent(content);
        JsonNode node = MAPPER.readTree(jsonContent);
        return MAPPER.convertValue(node, Map.class);
    }

    public static String extractJsonContent(String content) {
        String normalized = content.strip();
        if (!normalized.startsWith("```")) {
            return normalized;
        }

        String[] lines = normalized.split("\n");
        if (lines.length < 2) {
            return normalized;
        }

        String firstLine = lines[0].strip().toLowerCase();
        String lastLine = lines[lines.length - 1].strip();

        if (!lastLine.startsWith("```")) {
            return normalized;
        }

        if (firstLine.equals("```") || firstLine.equals("```json")
                || firstLine.equals("```javascript") || firstLine.equals("```js")) {
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i < lines.length - 1; i++) {
                if (i > 1) sb.append("\n");
                sb.append(lines[i]);
            }
            return sb.toString().strip();
        }

        return normalized;
    }

    private List<String> formatJsonIssues(Exception e) {
        if (e instanceof JsonProcessingException jpe) {
            return List.of("JSON语法错误：第" + jpe.getLocation().getLineNr()
                    + "行第" + jpe.getLocation().getColumnNr() + "列附近 " + jpe.getOriginalMessage() + "。");
        }
        return List.of(e.getMessage());
    }

    private void emitProgress(Consumer<String> callback, String message) {
        if (callback != null) {
            callback.accept(message);
        }
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() > maxLen ? s.substring(0, maxLen) + "..." : s;
    }
}
