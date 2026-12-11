package com.lighthouse.learning.certification;

import com.lighthouse.learning.platform.web.ApiException;
import java.io.IOException;
import org.springframework.web.multipart.MultipartFile;

record EvidenceUpload(byte[] content, String contentType, String fileName, String sha256) {

    static final long MAX_BYTES = 10L * 1024 * 1024;

    static EvidenceUpload of(MultipartFile file) {
        if (file.getSize() > MAX_BYTES) {
            throw ApiException.payloadTooLarge("The evidence file exceeds 10 MB.");
        }
        byte[] content = read(file);
        return new EvidenceUpload(content, ContentSniffer.sniff(content), EvidenceFileNames.sanitize(file.getOriginalFilename()),
                EvidenceDigest.sha256(content));
    }

    private static byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw ApiException.badRequest("The evidence file could not be read.");
        }
    }
}
