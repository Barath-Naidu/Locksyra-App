package secure_vault.util;

import secure_vault.exception.BadRequestException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Validates uploaded filenames, extensions, declared MIME types, and file magic bytes.
 */
public final class FileValidationUtil {

    private static final Map<String, Set<String>> ALLOWED_EXTENSION_MIMES = Map.ofEntries(
            Map.entry("pdf", Set.of("application/pdf")),
            Map.entry("doc", Set.of("application/msword", "application/octet-stream")),
            Map.entry("docx", Set.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/zip", "application/octet-stream")),
            Map.entry("xls", Set.of("application/vnd.ms-excel", "application/octet-stream")),
            Map.entry("xlsx", Set.of("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/zip", "application/octet-stream")),
            Map.entry("ppt", Set.of("application/vnd.ms-powerpoint", "application/octet-stream")),
            Map.entry("pptx", Set.of("application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/zip", "application/octet-stream")),
            Map.entry("jpg", Set.of("image/jpeg", "image/pjpeg")),
            Map.entry("jpeg", Set.of("image/jpeg", "image/pjpeg")),
            Map.entry("png", Set.of("image/png")),
            Map.entry("txt", Set.of("text/plain", "application/octet-stream"))
    );

    private static final Map<String, String> CANONICAL_MIME_BY_EXT = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("png", "image/png"),
            Map.entry("txt", "text/plain")
    );

    private FileValidationUtil() {
    }

    public record ValidatedFile(String sanitizedFilename, String extension, String canonicalMimeType) {
    }

    public static ValidatedFile validate(String originalFilename, String declaredMimeType, byte[] content, long maxSizeBytes) {
        if (content == null || content.length == 0) {
            throw new BadRequestException("Cannot upload an empty file.");
        }
        if (content.length > maxSizeBytes) {
            throw new BadRequestException("File exceeds maximum allowed size of " + (maxSizeBytes / (1024 * 1024)) + " MB.");
        }

        String sanitized = sanitizeFilename(originalFilename);
        String ext = extractExtension(sanitized);
        if (!ALLOWED_EXTENSION_MIMES.containsKey(ext)) {
            throw new BadRequestException("Unsupported file type '." + ext + "'. Supported formats: PDF, DOC, DOCX, XLS, XLSX, PPT, PPTX, JPG, JPEG, PNG, TXT.");
        }

        String normalizedMime = declaredMimeType == null ? "" : declaredMimeType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (!normalizedMime.isEmpty() && !ALLOWED_EXTENSION_MIMES.get(ext).contains(normalizedMime)) {
            throw new BadRequestException("Declared MIME type '" + normalizedMime + "' does not match file extension '." + ext + "'.");
        }

        if (!matchesMagicSignature(ext, content)) {
            throw new BadRequestException("File content signature does not match '." + ext + "' format.");
        }

        return new ValidatedFile(sanitized, ext, CANONICAL_MIME_BY_EXT.get(ext));
    }

    public static String sanitizeFilename(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Filename is required.");
        }
        String base = raw.replace("\\", "/");
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        base = base.replaceAll("[\\p{Cntrl}]", "").trim();
        if (base.isEmpty() || base.equals(".") || base.equals("..")) {
            throw new BadRequestException("Invalid filename.");
        }
        return base.length() > 255 ? base.substring(0, 255) : base;
    }

    public static String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot <= 0 || dot == filename.length() - 1) {
            throw new BadRequestException("File must have a valid extension.");
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static boolean matchesMagicSignature(String ext, byte[] bytes) {
        return switch (ext) {
            case "pdf" -> startsWith(bytes, new byte[]{0x25, 0x50, 0x44, 0x46, 0x2D}); // %PDF-
            case "png" -> startsWith(bytes, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
            case "jpg", "jpeg" -> startsWith(bytes, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
            case "doc", "xls", "ppt" -> startsWith(bytes, new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1});
            case "docx", "xlsx", "pptx" -> isValidOoxmlZip(bytes, ext);
            case "txt" -> isValidUtf8Text(bytes);
            default -> false;
        };
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidOoxmlZip(byte[] bytes, String ext) {
        if (!startsWith(bytes, new byte[]{0x50, 0x4B, 0x03, 0x04})) {
            return false;
        }
        String requiredPrefix = switch (ext) {
            case "docx" -> "word/";
            case "xlsx" -> "xl/";
            case "pptx" -> "ppt/";
            default -> "";
        };
        boolean hasContentTypes = false;
        boolean hasTypeDir = false;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            int entriesChecked = 0;
            while ((entry = zis.getNextEntry()) != null && entriesChecked < 200) {
                entriesChecked++;
                String name = entry.getName();
                if ("[Content_Types].xml".equals(name)) {
                    hasContentTypes = true;
                }
                if (name.startsWith(requiredPrefix)) {
                    hasTypeDir = true;
                }
                if (hasContentTypes && hasTypeDir) {
                    return true;
                }
            }
        } catch (IOException e) {
            return false;
        }
        return hasContentTypes && hasTypeDir;
    }

    private static boolean isValidUtf8Text(byte[] bytes) {
        int sampleLen = Math.min(bytes.length, 8192);
        for (int i = 0; i < sampleLen; i++) {
            if (bytes[i] == 0x00) {
                return false; // reject binary files masquerading as .txt
            }
        }
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes, 0, sampleLen));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }
}
