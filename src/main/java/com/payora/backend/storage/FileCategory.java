package com.payora.backend.storage;

import static com.payora.backend.storage.FileType.*;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

public enum FileCategory {

    //          folder       public  max size  max files  allowed types
    AVATAR     ("avatars",   true,   mb(2),    1,  EnumSet.of(JPG, PNG, WEBP)),
    POST_MEDIA ("posts",     true,   mb(50),   10, EnumSet.of(JPG, PNG, WEBP, GIF, MP4, MOV, WEBM)),
    DOCUMENT   ("documents", false,  mb(5),    5,  EnumSet.of(PDF, JPG, PNG));

    private final String folder;
    private final boolean publicAccess;
    private final long maxSizeBytes;
    private final int maxFiles;
    private final Set<FileType> allowedTypes;

    FileCategory(String folder, boolean publicAccess, long maxSizeBytes, int maxFiles, Set<FileType> allowedTypes) {
        this.folder = folder;
        this.publicAccess = publicAccess;
        this.maxSizeBytes = maxSizeBytes;
        this.maxFiles = maxFiles;
        this.allowedTypes = allowedTypes;
    }

    private static long mb(int n) { return n * 1024L * 1024L; }

    public String folder() { return folder; }
    public boolean isPublic() { return publicAccess; }
    public long maxSizeBytes() { return maxSizeBytes; }
    public long maxSizeMb() { return maxSizeBytes / (1024 * 1024); }
    public int maxFiles() { return maxFiles; }
    public Set<FileType> allowedTypes() { return allowedTypes; }

    public String allowedExtensions() {
        return allowedTypes.stream().map(FileType::extension).collect(Collectors.joining(", "));
    }
}
