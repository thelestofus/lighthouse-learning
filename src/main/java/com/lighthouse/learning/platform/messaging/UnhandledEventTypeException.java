package com.lighthouse.learning.platform.messaging;

public class UnhandledEventTypeException extends RuntimeException {

    public UnhandledEventTypeException(String message) {
        super(message);
    }
}
