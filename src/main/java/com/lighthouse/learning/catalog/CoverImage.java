package com.lighthouse.learning.catalog;

import com.lighthouse.learning.certification.ContentSniffer;
import com.lighthouse.learning.platform.web.ApiException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import org.springframework.web.multipart.MultipartFile;

record CoverImage(byte[] content, String contentType) {

    static final long MAX_BYTES = 5L * 1024 * 1024;

    private static final String WEBP_TYPE = "image/webp";
    private static final Set<String> SNIFFED_TYPES = Set.of("image/png", "image/jpeg");
    private static final byte[] RIFF = "RIFF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] WEBP = "WEBP".getBytes(StandardCharsets.US_ASCII);

    static CoverImage of(MultipartFile file) {
        if (file.getSize() > MAX_BYTES) {
            throw tooLarge();
        }
        try {
            return of(file.getBytes());
        } catch (IOException exception) {
            throw ApiException.badRequest("The cover image could not be read.");
        }
    }

    static CoverImage of(byte[] content) {
        if (content.length == 0) {
            throw ApiException.badRequest("The cover image is empty.");
        }
        if (content.length > MAX_BYTES) {
            throw tooLarge();
        }
        return detect(content).orElseThrow(() -> ApiException.badRequest("The cover image must be a PNG, JPEG or WebP file."));
    }

    static Optional<CoverImage> detect(byte[] content) {
        if (content.length == 0 || content.length > MAX_BYTES) {
            return Optional.empty();
        }
        if (isWebp(content)) {
            return Optional.of(new CoverImage(content, WEBP_TYPE));
        }
        String sniffed = ContentSniffer.sniff(content);
        return SNIFFED_TYPES.contains(sniffed) ? Optional.of(new CoverImage(content, sniffed)) : Optional.empty();
    }

    private static boolean isWebp(byte[] content) {
        return content.length >= 12 && Arrays.equals(content, 0, 4, RIFF, 0, 4) && Arrays.equals(content, 8, 12, WEBP, 0, 4);
    }

    private static ApiException tooLarge() {
        return ApiException.payloadTooLarge("The cover image exceeds 5 MB.");
    }
}
