package com.payora.backend.storage;

public record StoredFile(
        String path,        
        String originalName,
        String extension,   
        String contentType, 
        FileType.Kind kind, 
        long size           
) {}
