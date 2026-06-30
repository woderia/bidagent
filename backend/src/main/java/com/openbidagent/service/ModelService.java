package com.openbidagent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openbidagent.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * 模型列表查询服务。
 */
@Slf4j
@Service
public class ModelService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 获取可用模型列表，通过调用 /v1/models 接口。
     *
     * @param apiKey  API 密钥
     * @param baseUrl API 基础地址
     */
    public List<String> getAvailableModels(String apiKey, String baseUrl) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new AppException("请先输入API Key", 400);
        }

        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://api.openai.com";
        }
        // Ensure base URL doesn't end with /
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }

        String modelsUrl = baseUrl + "/v1/models";

        try {
            RestTemplate restTemplate = new RestTemplate();
            HttpHeaders headers = new HttpHeaders();
            headers.set("Authorization", "Bearer " + apiKey);
            headers.set("Content-Type", "application/json");
            HttpEntity<String> entity = new HttpEntity<>(headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    modelsUrl, HttpMethod.GET, entity, String.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new AppException("获取模型列表失败: HTTP " + response.getStatusCode(), 502);
            }

            JsonNode root = MAPPER.readTree(response.getBody());
            JsonNode data = root.get("data");
            if (data == null || !data.isArray()) {
                return List.of();
            }

            Set<String> keywords = Set.of("gpt", "claude", "chat", "llama", "qwen", "deepseek");
            Set<String> chatModels = new TreeSet<>();

            for (JsonNode model : data) {
                String modelId = model.has("id") ? model.get("id").asText() : "";
                String lower = modelId.toLowerCase();
                if (keywords.stream().anyMatch(lower::contains)) {
                    chatModels.add(modelId);
                }
            }

            return new ArrayList<>(chatModels);

        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException("获取模型列表失败: " + e.getMessage(), 502);
        }
    }
}
