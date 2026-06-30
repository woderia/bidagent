package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TaskDto {
    private String id;
    private String name;

    @JsonProperty("current_step")
    private int currentStep;

    @JsonProperty("file_content")
    private String fileContent;

    @JsonProperty("project_overview")
    private String projectOverview;

    @JsonProperty("tech_requirements")
    private String techRequirements;

    @JsonProperty("outline_data")
    private String outlineData;

    @JsonProperty("content_by_id")
    private String contentById;

    @JsonProperty("selected_template")
    private String selectedTemplate;

    @JsonProperty("created_at")
    private String createdAt;

    @JsonProperty("updated_at")
    private String updatedAt;
}
