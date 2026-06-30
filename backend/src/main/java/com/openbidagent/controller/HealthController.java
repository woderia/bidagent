package com.openbidagent.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 健康检查端点。
 */
@RestController
public class HealthController {

    @Value("${app.name:AI写标书助手}")
    private String appName;

    @Value("${app.version:2.0.0}")
    private String appVersion;

    @GetMapping("/health")
    public Map<String, String> healthCheck() {
        return Map.of(
                "status", "healthy",
                "app_name", appName,
                "version", appVersion
        );
    }

    @GetMapping("/")
    public Map<String, String> root() {
        return Map.of(
                "message", "欢迎使用 " + appName + " API",
                "version", appVersion,
                "health", "/health"
        );
    }
}
