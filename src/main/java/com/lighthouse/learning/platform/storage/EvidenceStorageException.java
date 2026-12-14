package com.lighthouse.learning.platform.storage;

public class EvidenceStorageException extends RuntimeException {

    public static final class MissingObject extends EvidenceStorageException {

        public MissingObject(Throwable cause) {
            super("Stored object not found", cause);
        }
    }

    public EvidenceStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
