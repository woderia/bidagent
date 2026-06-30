package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnalysisRequest {

    @JsonProperty("file_content")
    private String fileContent;

    @JsonProperty("analysis_type")
    private String analysisType; // "overview" or "requirements"
}
