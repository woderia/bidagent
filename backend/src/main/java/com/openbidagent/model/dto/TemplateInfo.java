package com.openbidagent.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 模板信息 DTO — 包含模板元数据和样式检测结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TemplateInfo {
    private String name;
    private String filename;
    private boolean isDefault;
    private Map<String, StyleInfo> styles;
    private List<String> warnings;
    private int preExistingParagraphs;
    private String pageSetup;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StyleInfo {
        private boolean found;
        private String displayName;
    }
}
