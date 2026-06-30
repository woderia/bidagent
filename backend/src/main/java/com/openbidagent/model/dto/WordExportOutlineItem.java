package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WordExportOutlineItem {
    private String id;
    private String title;
    private String description;
    private List<WordExportOutlineItem> children;
    private String content;
}
