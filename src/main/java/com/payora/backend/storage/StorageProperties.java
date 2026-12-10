package com.payora.backend.storage;

import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(String uploadDir, String publicUrl) {

    public StorageProperties {
        if (uploadDir == null || uploadDir.isBlank()) {
            uploadDir = "uploads";
        }
        if (publicUrl == null || publicUrl.isBlank()) {
            publicUrl = "http://localhost:8080";
        }
        if (publicUrl.endsWith("/")) {
            publicUrl = publicUrl.substring(0, publicUrl.length() - 1);
        }
    }

    public Path publicDir() {
        return Path.of(uploadDir).toAbsolutePath().normalize().resolve("public");
    }

    public Path privateDir() {
        return Path.of(uploadDir).toAbsolutePath().normalize().resolve("private");
    }
}