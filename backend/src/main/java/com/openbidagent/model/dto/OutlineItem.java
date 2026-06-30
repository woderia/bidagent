package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class OutlineItem {
    private String id;
    private String title;
    private String description;

    @JsonProperty("source_requirement_id")
    private String sourceRequirementId;

    @JsonProperty("source_requirement_title")
    private String sourceRequirementTitle;

    private List<OutlineItem> children;
    private String content;
}
