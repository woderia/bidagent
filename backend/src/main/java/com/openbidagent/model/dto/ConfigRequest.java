package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ConfigRequest {

    @JsonProperty("api_key")
    private String apiKey = "";

    @JsonProperty("base_url")
    private String baseUrl;

    @JsonProperty("model_name")
    private String modelName = "gpt-3.5-turbo";
}
