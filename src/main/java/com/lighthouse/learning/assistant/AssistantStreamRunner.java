package com.lighthouse.learning.assistant;

import com.lighthouse.learning.platform.web.CorrelationId;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

@Component
class AssistantStreamRunner {

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    void run(Runnable work) {
        String correlationId = CorrelationId.current();
        executor.execute(() -> {
            MDC.put(CorrelationId.MDC_KEY, correlationId);
            try {
                work.run();
            } finally {
                MDC.remove(CorrelationId.MDC_KEY);
            }
        });
    }

    @PreDestroy
    void stop() {
        executor.shutdown();
    }
}
