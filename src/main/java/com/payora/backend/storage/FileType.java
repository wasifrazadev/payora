package com.payora.backend.storage;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

public enum FileType {

    JPG("jpg", "image/jpeg", Kind.IMAGE),
    PNG("png", "image/png", Kind.IMAGE),
    GIF("gif", "image/gif", Kind.IMAGE),
    WEBP("webp", "image/webp", Kind.IMAGE),
    PDF("pdf", "application/pdf", Kind.DOCUMENT),
    MP4("mp4", "video/mp4", Kind.VIDEO),
    MOV("mov", "video/quicktime", Kind.VIDEO),
    WEBM("webm", "video/webm", Kind.VIDEO),  
    AVI("avi", "video/x-msvideo", Kind.VIDEO);

    public enum Kind { IMAGE, VIDEO, DOCUMENT }

    private final String extension;
    private final String contentType;
    private final Kind kind;

    FileType(String extension, String contentType, Kind kind) {
        this.extension = extension;
        this.contentType = contentType;
        this.kind = kind;
    }

    public String extension() { return extension; }
    public String contentType() { return contentType; }
    public Kind kind() { return kind; }

    public static Optional<FileType> detect(byte[] h) {
        if (starts(h, 0xFF, 0xD8, 0xFF)) return Optional.of(JPG);
        if (starts(h, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) return Optional.of(PNG);
        if (ascii(h, 0, "GIF87a") || ascii(h, 0, "GIF89a")) return Optional.of(GIF);
        if (ascii(h, 0, "%PDF-")) return Optional.of(PDF);
        if (starts(h, 0x1A, 0x45, 0xDF, 0xA3)) return Optional.of(WEBM);

        if (ascii(h, 0, "RIFF")) {
            if (ascii(h, 8, "WEBP")) return Optional.of(WEBP);
            if (ascii(h, 8, "AVI ")) return Optional.of(AVI);
        }

        if (ascii(h, 4, "ftyp") && h.length >= 12) {
            String brand = new String(h, 8, 4, StandardCharsets.US_ASCII);
            if (brand.equals("qt  ")) return Optional.of(MOV);
            // HEIC jaisi images bhi ftyp use karti hain, isliye sirf video wale brands allow
            if (brand.startsWith("iso") || brand.startsWith("mp4") || brand.equals("avc1") || brand.equals("M4V ")) {
                return Optional.of(MP4);
            }
        }
        return Optional.empty();
    }

    private static boolean starts(byte[] h, int... expected) {
        if (h.length < expected.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if ((h[i] & 0xFF) != expected[i]) return false;
        }
        return true;
    }

    private static boolean ascii(byte[] h, int offset, String text) {
        if (h.length < offset + text.length()) return false;
        for (int i = 0; i < text.length(); i++) {
            if (h[offset + i] != (byte) text.charAt(i)) return false;
        }
        return true;
    }
}
