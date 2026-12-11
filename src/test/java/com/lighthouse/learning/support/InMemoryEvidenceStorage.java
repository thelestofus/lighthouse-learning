package com.lighthouse.learning.support;

import com.lighthouse.learning.platform.storage.EvidenceStorage;
import com.lighthouse.learning.platform.storage.EvidenceStorageException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryEvidenceStorage implements EvidenceStorage {

    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();
    private volatile boolean failing;

    public void failAll(boolean failing) {
        this.failing = failing;
    }

    public void clear() {
        objects.clear();
        failing = false;
    }

    public Set<String> keys() {
        return Set.copyOf(objects.keySet());
    }

    public void tamper(String objectKey, byte[] content) {
        objects.put(objectKey, content);
    }

    @Override
    public void put(String objectKey, byte[] content, String contentType) {
        requireAvailable();
        objects.put(objectKey, content.clone());
    }

    @Override
    public byte[] get(String objectKey) {
        requireAvailable();
        byte[] content = objects.get(objectKey);
        if (content == null) {
            throw new EvidenceStorageException("No such object", null);
        }
        return content.clone();
    }

    @Override
    public void delete(String objectKey) {
        requireAvailable();
        objects.remove(objectKey);
    }

    private void requireAvailable() {
        if (failing) {
            throw new EvidenceStorageException("Storage unavailable", null);
        }
    }
}
