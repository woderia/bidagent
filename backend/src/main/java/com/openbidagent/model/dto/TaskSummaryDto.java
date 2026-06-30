package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TaskSummaryDto {
    private String id;
    private String name;

    @JsonProperty("current_step")
    private int currentStep;

    @JsonProperty("created_at")
    private String createdAt;

    @JsonProperty("updated_at")
    private String updatedAt;

    @JsonProperty("has_file")
    private boolean hasFile;

    @JsonProperty("has_overview")
    private boolean hasOverview;

    @JsonProperty("has_outline")
    private boolean hasOutline;

    @JsonProperty("has_content")
    private boolean hasContent;
}
