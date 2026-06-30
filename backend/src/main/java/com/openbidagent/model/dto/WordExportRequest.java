package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WordExportRequest {

    @JsonProperty("project_name")
    private String projectName;

    private List<WordExportOutlineItem> outline;

    // 模板名称，null 时使用默认模板
    private String template;

    // 占位符变量（用户自定义键值对）
    private Map<String, String> variables;

    // 样式配置（优先级高于模板）
    private ExportStylesDto styles;
}
