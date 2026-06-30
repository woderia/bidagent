package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChapterContentRequest {

    private Map<String, Object> chapter;

    @JsonProperty("parent_chapters")
    private List<Map<String, Object>> parentChapters;

    @JsonProperty("sibling_chapters")
    private List<Map<String, Object>> siblingChapters;

    @JsonProperty("project_overview")
    private String projectOverview = "";
}
