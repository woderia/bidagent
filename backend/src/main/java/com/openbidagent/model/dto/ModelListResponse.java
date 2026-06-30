package com.openbidagent.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ModelListResponse {
    private List<String> models;
    private boolean success;
    private String message = "";
}
