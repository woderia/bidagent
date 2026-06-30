package com.openbidagent.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.UUID;

/**
 * 数据库初始化配置，启动时自动建表。
 */
@Slf4j
@Configuration
public class DatabaseConfig {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PostConstruct
    public void init() {
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS tasks (
                id VARCHAR(36) PRIMARY KEY,
                name VARCHAR(255) NOT NULL,
                current_step INT DEFAULT 0,
                file_content LONGTEXT,
                project_overview LONGTEXT,
                tech_requirements LONGTEXT,
                outline_data LONGTEXT,
                content_by_id LONGTEXT,
                selected_template VARCHAR(255) DEFAULT '',
                created_at VARCHAR(64) NOT NULL,
                updated_at VARCHAR(64) NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
        """);
        log.info("MySQL tasks 表已就绪");

        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS model_configs (
                id VARCHAR(36) PRIMARY KEY,
                name VARCHAR(255) NOT NULL,
                api_key VARCHAR(512) NOT NULL DEFAULT '',
                base_url VARCHAR(512) DEFAULT '',
                model_name VARCHAR(255) NOT NULL DEFAULT '',
                model_type VARCHAR(20) NOT NULL DEFAULT 'TEXT',
                is_default TINYINT(1) NOT NULL DEFAULT 0,
                created_at VARCHAR(64) NOT NULL,
                updated_at VARCHAR(64) NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
        """);
        log.info("MySQL model_configs 表已就绪");

        // 一次性数据迁移：从旧 JSON 文件导入
        migrateFromLegacyConfig();
    }

    /**
     * 检查 ~/.ai_write_helper/user_config.json 是否存在且 model_configs 表为空，
     * 若满足则自动导入为一条 TEXT 类型默认记录。
     */
    private void migrateFromLegacyConfig() {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM model_configs", Integer.class);
            if (count != null && count > 0) {
                return; // 已有数据，无需迁移
            }

            String home = System.getProperty("user.home");
            Path legacyFile = Paths.get(home, ".ai_write_helper", "user_config.json");
            if (!Files.exists(legacyFile)) {
                return;
            }

            JsonNode node = MAPPER.readTree(legacyFile.toFile());
            String apiKey = node.has("api_key") ? node.get("api_key").asText("") : "";
            String baseUrl = node.has("base_url") ? node.get("base_url").asText("") : "";
            String modelName = node.has("model_name") ? node.get("model_name").asText("") : "";

            if (apiKey.isBlank() && modelName.isBlank()) {
                return; // 空配置，跳过
            }

            String now = Instant.now().toString();
            jdbcTemplate.update(
                    """
                    INSERT INTO model_configs (id, name, api_key, base_url, model_name, model_type, is_default, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    UUID.randomUUID().toString(),
                    "从旧配置导入",
                    apiKey,
                    baseUrl,
                    modelName,
                    "TEXT",
                    1,
                    now,
                    now
            );
            log.info("已从 {} 迁移旧模型配置到数据库", legacyFile);

        } catch (Exception e) {
            log.warn("旧配置文件迁移失败（可忽略）: {}", e.getMessage());
        }
    }
}
