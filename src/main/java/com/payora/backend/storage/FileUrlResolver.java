package com.payora.backend.storage;

import org.springframework.stereotype.Component;

@Component
public class FileUrlResolver {

    private final String baseUrl;

    public FileUrlResolver(StorageProperties props) {
        this.baseUrl = props.publicUrl();
    }

    public String toUrl(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        if (path.startsWith("http://") || path.startsWith("https://")) {
            return path;
        }
        // if (path.startsWith(FileStorageService.PRIVATE_PREFIX)) {
        //     return null;
        // }
        return baseUrl + (path.startsWith("/") ? path : "/" + path);
    }
}
