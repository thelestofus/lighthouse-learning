package com.lighthouse.learning.insight;

import com.lighthouse.learning.certification.ContentSniffer;
import com.lighthouse.learning.platform.web.ApiException;
import java.io.IOException;
import java.util.Map;
import org.springframework.web.multipart.MultipartFile;

record InsightDocument(byte[] content, String contentType, String fileName) {

    static final long MAX_BYTES = 10L * 1024 * 1024;

    private static final Map<String, String> EXTENSIONS = Map.of("application/pdf", "pdf", "image/png", "png", "image/jpeg", "jpg");

    static InsightDocument of(byte[] content) {
        if (content.length == 0) {
            throw ApiException.badRequest("The certificate file is empty.");
        }
        if (content.length > MAX_BYTES) {
            throw ApiException.payloadTooLarge("The certificate file exceeds 10 MB.");
        }
        String contentType = ContentSniffer.sniff(content);
        String extension = EXTENSIONS.get(contentType);
        if (extension == null) {
            throw ApiException.badRequest("The certificate must be a PDF, PNG or JPEG file.");
        }
        return new InsightDocument(content, contentType, "certificate." + extension);
    }

    static InsightDocument of(MultipartFile file) {
        if (file.getSize() > MAX_BYTES) {
            throw ApiException.payloadTooLarge("The certificate file exceeds 10 MB.");
        }
        try {
            return of(file.getBytes());
        } catch (IOException exception) {
            throw ApiException.badRequest("The certificate file could not be read.");
        }
    }
}
