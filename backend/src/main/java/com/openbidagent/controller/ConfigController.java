package com.openbidagent.controller;

import com.openbidagent.exception.AppException;
import com.openbidagent.model.dto.ConfigRequest;
import com.openbidagent.model.dto.ModelConfigDto;
import com.openbidagent.model.dto.ModelListResponse;
import com.openbidagent.service.ModelConfigManager;
import com.openbidagent.service.ModelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 配置管理 API。
 */
@Slf4j
@RestController
public class ConfigController {

    private final ModelConfigManager modelConfigManager;
    private final ModelService modelService;

    public ConfigController(ModelConfigManager modelConfigManager, ModelService modelService) {
        this.modelConfigManager = modelConfigManager;
        this.modelService = modelService;
    }

    // ===== 模型配置 CRUD =====

    /**
     * 列出所有模型配置。
     */
    @GetMapping("/api/model-config")
    public List<ModelConfigDto> listAll() {
        return modelConfigManager.listAll();
    }

    /**
     * 新建模型配置。
     */
    @PostMapping("/api/model-config")
    public ModelConfigDto create(@RequestBody ModelConfigDto dto) {
        try {
            return modelConfigManager.create(dto);
        } catch (Exception e) {
            log.error("新建模型配置失败", e);
            throw new AppException("新建模型配置失败: " + e.getMessage());
        }
    }

    /**
     * 获取单个配置。
     */
    @GetMapping("/api/model-config/{id}")
    public ModelConfigDto getById(@PathVariable String id) {
        return modelConfigManager.getById(id);
    }

    /**
     * 更新配置。
     */
    @PutMapping("/api/model-config/{id}")
    public ModelConfigDto update(@PathVariable String id, @RequestBody ModelConfigDto dto) {
        try {
            return modelConfigManager.update(id, dto);
        } catch (Exception e) {
            log.error("更新模型配置失败", e);
            throw new AppException("更新模型配置失败: " + e.getMessage());
        }
    }

    /**
     * 删除配置。
     */
    @DeleteMapping("/api/model-config/{id}")
    public void delete(@PathVariable String id) {
        try {
            modelConfigManager.delete(id);
        } catch (Exception e) {
            log.error("删除模型配置失败", e);
            throw new AppException("删除模型配置失败: " + e.getMessage());
        }
    }

    /**
     * 设为默认。
     */
    @PutMapping("/api/model-config/{id}/set-default")
    public ModelConfigDto setDefault(@PathVariable String id) {
        try {
            return modelConfigManager.setDefault(id);
        } catch (Exception e) {
            log.error("设置默认模型失败", e);
            throw new AppException("设置默认模型失败: " + e.getMessage());
        }
    }

    // ===== 查询可用模型列表 =====

    /**
     * 查询可用模型（从请求体取 apiKey/baseUrl）。
     */
    @PostMapping("/api/config/models")
    public ModelListResponse getAvailableModels(@RequestBody ConfigRequest config) {
        try {
            String apiKey = config.getApiKey();
            if (apiKey == null || apiKey.isBlank()) {
                return new ModelListResponse(List.of(), false, "请先输入API Key");
            }
            String baseUrl = config.getBaseUrl();
            if (baseUrl == null || baseUrl.isBlank()) {
                baseUrl = "https://api.openai.com";
            }

            List<String> models = modelService.getAvailableModels(apiKey, baseUrl);
            return new ModelListResponse(models, true, "获取到 " + models.size() + " 个模型");

        } catch (AppException e) {
            return new ModelListResponse(List.of(), false, e.getMessage());
        } catch (Exception e) {
            log.error("获取模型列表失败", e);
            return new ModelListResponse(List.of(), false, "获取模型列表失败: " + e.getMessage());
        }
    }
}
