package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ExportStylesDto {
    private String headingFont;
    private Integer headingSize;
    private Boolean headingBold;
    private String bodyFont;
    private Integer bodySize;
    private String pageSize;
    private String margin;
}
