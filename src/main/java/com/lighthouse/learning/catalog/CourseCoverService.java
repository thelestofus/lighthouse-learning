package com.lighthouse.learning.catalog;

import com.lighthouse.learning.catalog.CourseCoverStore.CoverChange;
import com.lighthouse.learning.catalog.CourseCoverStore.StoredCover;
import com.lighthouse.learning.insight.InsightService;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.storage.EvidenceStorage;
import com.lighthouse.learning.platform.storage.EvidenceStorageException;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
@Slf4j
public class CourseCoverService {

    private static final String KEY_PREFIX = "course-covers/";
    private static final long MAX_ENCODED_CHARACTERS = (CoverImage.MAX_BYTES + 2) / 3 * 4;

    private final CourseCoverStore store;
    private final EvidenceStorage storage;
    private final InsightService insights;

    public CourseView replace(AuthenticatedUser user, String courseId, MultipartFile file) {
        OperationLog operation = OperationLog.start(log, "catalog.cover.replace");
        CoverImage image = CoverImage.of(file);
        store.requireCourse(courseId);
        StoredCover cover = new StoredCover(KEY_PREFIX + UUID.randomUUID(), image.contentType());
        put(operation, cover, image);
        CoverChange change = swap(user, courseId, cover);
        change.previousKey().ifPresent(this::discard);
        operation.success(Map.of("courseId", courseId, "contentType", image.contentType(), "sizeBytes", image.content().length));
        return change.course();
    }

    public CourseView remove(AuthenticatedUser user, String courseId) {
        OperationLog operation = OperationLog.start(log, "catalog.cover.remove");
        CoverChange change = store.clear(user, courseId);
        change.previousKey().ifPresent(this::discard);
        operation.success(Map.of("courseId", courseId, "removed", change.previousKey().isPresent()));
        return change.course();
    }

    public CoverImage read(String courseId) {
        StoredCover cover = store.find(courseId).orElseThrow(() -> ApiException.notFound("The course has no cover image."));
        try {
            return new CoverImage(storage.get(cover.objectKey()), cover.contentType());
        } catch (EvidenceStorageException exception) {
            throw ApiException.badGateway("storage-unavailable", "The cover image could not be read. Try again later.");
        }
    }

    public CoverImage draft(String userToken, CoverDraftCommand command) {
        JsonNode answer = insights.draftCover(userToken, command.toRequest());
        return decoded(answer).orElseThrow(() -> {
            log.atWarn().addKeyValue("operation", "catalog.cover.draft").addKeyValue("outcome", "invalid_image").log("catalog.cover.draft");
            return ApiException.serviceUnavailable("insight-unavailable", "AI could not draft a cover. Try again later.");
        });
    }

    private void put(OperationLog operation, StoredCover cover, CoverImage image) {
        try {
            storage.put(cover.objectKey(), image.content(), image.contentType());
        } catch (EvidenceStorageException exception) {
            operation.write("failed", Map.of("errorClass", exception.getClass().getName(), "objectKey", cover.objectKey()));
            throw ApiException.badGateway("storage-unavailable", "The cover image could not be stored. Try again later.");
        }
    }

    private CoverChange swap(AuthenticatedUser user, String courseId, StoredCover cover) {
        try {
            return store.replace(user, courseId, cover);
        } catch (RuntimeException exception) {
            discard(cover.objectKey());
            throw exception;
        }
    }

    private void discard(String objectKey) {
        try {
            storage.delete(objectKey);
        } catch (EvidenceStorageException exception) {
            log.atWarn()
                    .addKeyValue("operation", "catalog.cover.discard")
                    .addKeyValue("outcome", "failed")
                    .addKeyValue("objectKey", objectKey)
                    .addKeyValue("errorClass", exception.getClass().getName())
                    .log("catalog.cover.discard");
        }
    }

    private static Optional<CoverImage> decoded(JsonNode answer) {
        JsonNode image = answer.get("image");
        if (image == null || !image.isString() || image.stringValue().length() > MAX_ENCODED_CHARACTERS) {
            return Optional.empty();
        }
        try {
            return CoverImage.detect(Base64.getDecoder().decode(image.stringValue()));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
