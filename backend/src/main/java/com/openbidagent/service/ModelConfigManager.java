package com.openbidagent.service;

import com.openbidagent.exception.AppException;
import com.openbidagent.model.dto.ModelConfigDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 模型配置 CRUD 管理器，数据存储在 MySQL model_configs 表。
 */
@Slf4j
@Component
public class ModelConfigManager {

    private final JdbcTemplate jdbcTemplate;

    private static final RowMapper<ModelConfigDto> ROW_MAPPER = (ResultSet rs, int rowNum) -> {
        ModelConfigDto dto = new ModelConfigDto();
        dto.setId(rs.getString("id"));
        dto.setName(rs.getString("name"));
        dto.setApiKey(rs.getString("api_key"));
        dto.setBaseUrl(rs.getString("base_url"));
        dto.setModelName(rs.getString("model_name"));
        dto.setModelType(rs.getString("model_type"));
        dto.setDefault(rs.getInt("is_default") == 1);
        dto.setCreatedAt(rs.getString("created_at"));
        dto.setUpdatedAt(rs.getString("updated_at"));
        return dto;
    };

    public ModelConfigManager(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 查询全部模型配置，按 model_type + name 排序。
     */
    public List<ModelConfigDto> listAll() {
        return jdbcTemplate.query(
                "SELECT * FROM model_configs ORDER BY model_type, name",
                ROW_MAPPER
        );
    }

    /**
     * 按 ID 查询。
     */
    public ModelConfigDto getById(String id) {
        List<ModelConfigDto> results = jdbcTemplate.query(
                "SELECT * FROM model_configs WHERE id = ?",
                ROW_MAPPER,
                id
        );
        if (results.isEmpty()) {
            throw new AppException("模型配置不存在: " + id, 404);
        }
        return results.get(0);
    }

    /**
     * 新建模型配置。
     */
    public ModelConfigDto create(ModelConfigDto dto) {
        String id = UUID.randomUUID().toString();
        String now = Instant.now().toString();

        // 若标记为默认，先清除同类型其他默认
        if (dto.isDefault()) {
            clearDefaultByType(dto.getModelType());
        }

        jdbcTemplate.update(
                """
                INSERT INTO model_configs (id, name, api_key, base_url, model_name, model_type, is_default, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id,
                dto.getName(),
                dto.getApiKey() != null ? dto.getApiKey() : "",
                dto.getBaseUrl() != null ? dto.getBaseUrl() : "",
                dto.getModelName() != null ? dto.getModelName() : "",
                dto.getModelType() != null ? dto.getModelType() : "TEXT",
                dto.isDefault() ? 1 : 0,
                now,
                now
        );

        return getById(id);
    }

    /**
     * 更新模型配置。
     */
    public ModelConfigDto update(String id, ModelConfigDto dto) {
        // 先确认记录存在
        ModelConfigDto existing = getById(id);

        // 若标记为默认，先清除同类型其他默认
        String modelType = dto.getModelType() != null ? dto.getModelType() : existing.getModelType();
        if (dto.isDefault()) {
            clearDefaultByTypeExcluding(modelType, id);
        }

        jdbcTemplate.update(
                """
                UPDATE model_configs
                SET name = ?, api_key = ?, base_url = ?, model_name = ?, model_type = ?, is_default = ?, updated_at = ?
                WHERE id = ?
                """,
                dto.getName() != null ? dto.getName() : existing.getName(),
                dto.getApiKey() != null ? dto.getApiKey() : existing.getApiKey(),
                dto.getBaseUrl() != null ? dto.getBaseUrl() : existing.getBaseUrl(),
                dto.getModelName() != null ? dto.getModelName() : existing.getModelName(),
                modelType,
                dto.isDefault() ? 1 : 0,
                Instant.now().toString(),
                id
        );

        return getById(id);
    }

    /**
     * 删除模型配置。
     */
    public void delete(String id) {
        getById(id); // 确认存在
        jdbcTemplate.update("DELETE FROM model_configs WHERE id = ?", id);
    }

    /**
     * 获取某类型的默认模型配置。
     */
    public ModelConfigDto getDefaultByType(String type) {
        List<ModelConfigDto> results = jdbcTemplate.query(
                "SELECT * FROM model_configs WHERE model_type = ? AND is_default = 1 LIMIT 1",
                ROW_MAPPER,
                type
        );
        if (results.isEmpty()) {
            // 若没有默认，尝试取同类型第一条
            results = jdbcTemplate.query(
                    "SELECT * FROM model_configs WHERE model_type = ? ORDER BY name LIMIT 1",
                    ROW_MAPPER,
                    type
            );
        }
        if (results.isEmpty()) {
            throw new AppException("没有可用的 " + type + " 类型模型配置，请先在系统配置中添加。", 400);
        }
        return results.get(0);
    }

    /**
     * 设为默认：同类型其他记录 is_default=false，本条设为 true。
     */
    public ModelConfigDto setDefault(String id) {
        ModelConfigDto existing = getById(id);
        clearDefaultByTypeExcluding(existing.getModelType(), id);

        jdbcTemplate.update(
                "UPDATE model_configs SET is_default = 1, updated_at = ? WHERE id = ?",
                Instant.now().toString(),
                id
        );
        return getById(id);
    }

    /**
     * 清除指定类型的所有默认标记。
     */
    private void clearDefaultByType(String type) {
        jdbcTemplate.update(
                "UPDATE model_configs SET is_default = 0 WHERE model_type = ? AND is_default = 1",
                type
        );
    }

    /**
     * 清除指定类型中排除某 ID 以外的默认标记。
     */
    private void clearDefaultByTypeExcluding(String type, String excludeId) {
        jdbcTemplate.update(
                "UPDATE model_configs SET is_default = 0 WHERE model_type = ? AND id != ? AND is_default = 1",
                type,
                excludeId
        );
    }
}
