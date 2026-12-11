package com.lighthouse.learning.request;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.test.web.servlet.MvcResult;

class ConcurrentDecisionIntegrationTest extends AbstractRequestIntegrationTest {

    @RepeatedTest(10)
    void givesOneSuccessAndOneStateChangedConflictForSimultaneousDecisions() throws Exception {
        String requestId = createRequest(PAID_COURSE);
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<MvcResult>> attempts = new ArrayList<>();
            for (String key : List.of("key-race-first", "key-race-second")) {
                attempts.add(pool.submit(decisionAfter(start, requestId, key)));
            }
            List<Integer> statuses = new ArrayList<>();
            for (Future<MvcResult> attempt : attempts) {
                MvcResult result = attempt.get();
                statuses.add(result.getResponse().getStatus());
                if (result.getResponse().getStatus() == 409) {
                    String body = result.getResponse().getContentAsString();
                    assertThat((String) JsonPath.read(body, "$.type")).isEqualTo("https://lighthouse.local/problems/state-changed");
                    assertThat((String) JsonPath.read(body, "$.request.id")).isEqualTo(requestId);
                    assertThat((String) JsonPath.read(body, "$.request.stage")).isEqualTo("TRAINING");
                }
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("approval_decision")).isEqualTo(1);
        assertThat(count("outbox_event")).isEqualTo(2);
        assertThat(column(requestId, "version")).isEqualTo("1");
    }

    private Callable<MvcResult> decisionAfter(CyclicBarrier start, String requestId, String key) {
        return () -> {
            start.await();
            return decide(requestId, manager(), "APPROVE", "MANAGER", 0, key).andReturn();
        };
    }
}
