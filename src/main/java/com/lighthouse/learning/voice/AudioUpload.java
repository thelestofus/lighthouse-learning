package com.lighthouse.learning.voice;

import com.lighthouse.learning.platform.web.ApiException;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import org.springframework.web.multipart.MultipartFile;

record AudioUpload(byte[] content, String contentType) {

    static final long MAX_BYTES = 2L * 1024 * 1024;
    private static final Set<String> TYPES = Set.of("audio/webm", "audio/ogg", "audio/mp4", "audio/mpeg", "audio/wav");

    static AudioUpload of(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("The audio is required.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw ApiException.payloadTooLarge("The audio exceeds 2 MiB.");
        }
        String contentType = baseType(file.getContentType());
        if (!TYPES.contains(contentType)) {
            throw ApiException.badRequest("The audio type is not supported.");
        }
        return new AudioUpload(read(file), contentType);
    }

    private static String baseType(String contentType) {
        return contentType == null ? "" : contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
    }

    private static byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw ApiException.badRequest("The audio could not be read.");
        }
    }
}
