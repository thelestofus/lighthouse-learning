package com.lighthouse.learning.platform.storage;

import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Component
@RequiredArgsConstructor
@Slf4j
class S3EvidenceStorage implements EvidenceStorage {

    private final S3Client client;
    private final StorageProperties properties;

    @Override
    public void put(String objectKey, byte[] content, String contentType) {
        PutObjectRequest request = PutObjectRequest.builder().bucket(properties.bucket()).key(objectKey)
                .contentType(contentType).build();
        timed("storage.put", objectKey, () -> client.putObject(request, RequestBody.fromBytes(content)));
    }

    @Override
    public byte[] get(String objectKey) {
        GetObjectRequest request = GetObjectRequest.builder().bucket(properties.bucket()).key(objectKey).build();
        return timed("storage.get", objectKey, () -> client.getObjectAsBytes(request).asByteArray());
    }

    @Override
    public void delete(String objectKey) {
        DeleteObjectRequest request = DeleteObjectRequest.builder().bucket(properties.bucket()).key(objectKey).build();
        timed("storage.delete", objectKey, () -> client.deleteObject(request));
    }

    private <T> T timed(String operation, String objectKey, Supplier<T> call) {
        long started = System.nanoTime();
        try {
            T result = call.get();
            logOutcome(operation, objectKey, "success", started, null);
            return result;
        } catch (SdkException exception) {
            logOutcome(operation, objectKey, "failed", started, exception);
            if (exception instanceof NoSuchKeyException) {
                throw new EvidenceStorageException.MissingObject(exception);
            }
            throw new EvidenceStorageException("Object storage call failed: " + operation, exception);
        }
    }

    private void logOutcome(String operation, String objectKey, String outcome, long startedNanos, SdkException failure) {
        LoggingEventBuilder event = log.atLevel(failure == null ? Level.INFO : Level.WARN)
                .addKeyValue("operation", operation)
                .addKeyValue("dependency", "garage")
                .addKeyValue("objectKey", objectKey)
                .addKeyValue("outcome", outcome)
                .addKeyValue("durationMs", (System.nanoTime() - startedNanos) / 1_000_000);
        if (failure != null) {
            event.addKeyValue("errorClass", failure.getClass().getName());
        }
        event.log(operation);
    }
}
