package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 模型配置 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ModelConfigDto {
    private String id;
    private String name;

    @JsonProperty("api_key")
    private String apiKey;

    @JsonProperty("base_url")
    private String baseUrl;

    @JsonProperty("model_name")
    private String modelName;

    /** TEXT / IMAGE / VECTOR */
    @JsonProperty("model_type")
    private String modelType;

    @JsonProperty("is_default")
    private boolean isDefault;

    @JsonProperty("created_at")
    private String createdAt;

    @JsonProperty("updated_at")
    private String updatedAt;
}
