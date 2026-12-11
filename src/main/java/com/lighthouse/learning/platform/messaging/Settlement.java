package com.lighthouse.learning.platform.messaging;

public enum Settlement {
    ACKNOWLEDGE,
    REQUEUE,
    RETRY_LATER,
    DEAD_LETTER
}
