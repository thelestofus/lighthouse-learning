package com.lighthouse.learning.platform.storage;

public interface EvidenceStorage {

    void put(String objectKey, byte[] content, String contentType);

    byte[] get(String objectKey);

    void delete(String objectKey);
}
