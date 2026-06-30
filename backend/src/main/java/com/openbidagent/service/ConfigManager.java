package com.openbidagent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

/**
 * 用户配置管理器，读写 ~/.ai_write_helper/user_config.json
 */
@Slf4j
@Component
public class ConfigManager {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Path configDir;
    private final Path configFile;

    public ConfigManager() {
        String home = System.getProperty("user.home");
        this.configDir = Paths.get(home, ".ai_write_helper");
        this.configFile = configDir.resolve("user_config.json");
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(configDir);
        } catch (IOException e) {
            log.warn("无法创建配置目录: {}", configDir, e);
        }
    }

    /**
     * 加载配置，返回包含 api_key, base_url, model_name 的 Map。
     */
    public Map<String, String> loadConfig() {
        Map<String, String> defaults = new HashMap<>();
        defaults.put("api_key", "");
        defaults.put("base_url", "");
        defaults.put("model_name", "gpt-3.5-turbo");

        if (Files.exists(configFile)) {
            try {
                JsonNode node = MAPPER.readTree(configFile.toFile());
                if (node.has("api_key")) defaults.put("api_key", node.get("api_key").asText(""));
                if (node.has("base_url")) defaults.put("base_url", node.get("base_url").asText(""));
                if (node.has("model_name")) defaults.put("model_name", node.get("model_name").asText("gpt-3.5-turbo"));
            } catch (Exception e) {
                log.warn("读取配置文件失败，使用默认配置: {}", e.getMessage());
            }
        }

        return defaults;
    }

    /**
     * 保存配置到本地 JSON 文件。
     */
    public boolean saveConfig(String apiKey, String baseUrl, String modelName) {
        try {
            ObjectNode node = MAPPER.createObjectNode();
            node.put("api_key", apiKey != null ? apiKey : "");
            node.put("base_url", baseUrl != null ? baseUrl : "");
            node.put("model_name", modelName != null ? modelName : "gpt-3.5-turbo");
            MAPPER.writerWithDefaultPrettyPrinter().writeValue(configFile.toFile(), node);
            return true;
        } catch (Exception e) {
            log.warn("保存配置文件失败: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 获取当前配置的 API Key。
     */
    public String getApiKey() {
        return loadConfig().get("api_key");
    }

    /**
     * 获取当前配置的 Base URL。
     */
    public String getBaseUrl() {
        return loadConfig().get("base_url");
    }

    /**
     * 获取当前配置的模型名称。
     */
    public String getModelName() {
        return loadConfig().get("model_name");
    }
}
