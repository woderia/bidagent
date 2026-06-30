package com.openbidagent.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OutlineRequest {

    private String overview;
    private String requirements;
    private String mode = "free"; // "free" or "aligned"

    @JsonProperty("uploaded_expand")
    private Boolean uploadedExpand = false;

    @JsonProperty("old_outline")
    private String oldOutline;

    @JsonProperty("old_document")
    private String oldDocument;
}
