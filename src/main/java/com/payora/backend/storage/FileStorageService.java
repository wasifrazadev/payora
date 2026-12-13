package com.payora.backend.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

@Service 
public class FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);

    private static final String PUBLIC_PREFIX = "/uploads/";   // public files path: /uploads/avatars/abc.jpg
    private static final String PRIVATE_PREFIX = "private/";   // private files path: private/documents/abc.pdf

    private final Path publicDir;
    private final Path privateDir;

    public FileStorageService(StorageProperties props) {
        this.publicDir = props.publicDir();
        this.privateDir = props.privateDir();
    }

    // ---------------- save ----------------

    public StoredFile save(MultipartFile file, FileCategory category) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Please select a file");
        }
        if (file.getSize() > category.maxSizeBytes()) {
            throw new AppException(ErrorCode.FILE_TOO_LARGE,
                    "File is too large. Maximum size is " + category.maxSizeMb() + " MB");
        }

        FileType type = detectType(file, category);
        String filename = UUID.randomUUID() + "." + type.extension();

        Path dir = (category.isPublic() ? publicDir : privateDir).resolve(category.folder());
        Path target = dir.resolve(filename).normalize();

        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(dir);
            Files.copy(in, target);
        } catch (IOException e) {
            log.error("Failed to store file", e);
            throw new AppException(ErrorCode.INTERNAL_ERROR);
        }

        String path = category.isPublic()
                ? PUBLIC_PREFIX + category.folder() + "/" + filename
                : PRIVATE_PREFIX + category.folder() + "/" + filename;

        return new StoredFile(path, cleanOriginalName(file.getOriginalFilename()),
                type.extension(), type.contentType(), type.kind(), file.getSize());
    }

    public List<StoredFile> saveAll(List<MultipartFile> files, FileCategory category) {
        if (files == null || files.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Please select at least one file");
        }
        if (files.size() > category.maxFiles()) {
            throw new AppException(ErrorCode.TOO_MANY_FILES,
                    "You can upload at most " + category.maxFiles() + " files at once");
        }

        List<StoredFile> saved = new ArrayList<>();
        try {
            for (MultipartFile file : files) {
                saved.add(save(file, category));
            }
            return saved;
        } catch (RuntimeException e) {
            saved.forEach(s -> delete(s.path()));
            throw e;
        }
    }

    // ---------------- delete ----------------

    public void delete(String path) {
        Path target = resolve(path);
        if (target == null) {
            return; 
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            log.warn("Could not delete file {}", target, e);
        }
    }

    public void deleteAll(Collection<String> paths) {
        if (paths != null) {
            paths.forEach(this::delete);
        }
    }

    // ---------------- helpers ----------------

    private FileType detectType(MultipartFile file, FileCategory category) {
        byte[] header;
        try (InputStream in = file.getInputStream()) {
            header = in.readNBytes(16);
        } catch (IOException e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Could not read the uploaded file");
        }

        return FileType.detect(header)
                .filter(category.allowedTypes()::contains)
                .orElseThrow(() -> new AppException(ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                        "Allowed file types: " + category.allowedExtensions()));
    }

    private Path resolve(String path) {
        if (path == null) return null;

        Path root;
        String relative;
        if (path.startsWith(PUBLIC_PREFIX)) {
            root = publicDir;
            relative = path.substring(PUBLIC_PREFIX.length());
        } else if (path.startsWith(PRIVATE_PREFIX)) {
            root = privateDir;
            relative = path.substring(PRIVATE_PREFIX.length());
        } else {
            return null;
        }

        try {
            Path target = root.resolve(relative).normalize();
            return target.startsWith(root) ? target : null;
        } catch (InvalidPathException e) {
            return null;
        }
    }

    private String cleanOriginalName(String name) {
        if (name == null) return null;
        String cleaned = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1)
                .replaceAll("\\p{Cntrl}", "")
                .trim();
        return cleaned.length() > 255 ? cleaned.substring(0, 255) : cleaned;
    }
}