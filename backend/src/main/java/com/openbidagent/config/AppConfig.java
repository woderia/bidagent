package com.openbidagent.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;
import java.io.File;

/**
 * 通用应用配置。
 */
@Configuration
public class AppConfig {

    @Value("${app.upload-dir:uploads}")
    private String uploadDir;

    @PostConstruct
    public void init() {
        File dir = new File(uploadDir);
        if (!dir.exists()) {
            dir.mkdirs();
        }
    }

    public String getUploadDir() {
        return uploadDir;
    }
}
