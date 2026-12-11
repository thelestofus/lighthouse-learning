package com.lighthouse.learning.assignment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

abstract class AbstractAssignmentIntegrationTest extends AbstractRequestIntegrationTest {

    protected ResultActions bulk(RequestPostProcessor user, List<UUID> personIds, String courseId, String type, String targetDate)
            throws Exception {
        String ids = String.join(",", personIds.stream().map(id -> "\"" + id + "\"").toList());
        String target = targetDate == null ? "null" : "\"" + targetDate + "\"";
        return mockMvc.perform(post("/api/learning/assignments/bulk").with(user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"personIds\":[%s],\"courseId\":\"%s\",\"type\":\"%s\",\"targetDate\":%s}"
                        .formatted(ids, courseId, type, target)));
    }

    protected ResultActions acceptAll(RequestPostProcessor user, List<String> assignmentIds) throws Exception {
        String ids = String.join(",", assignmentIds.stream().map(id -> "\"" + id + "\"").toList());
        return mockMvc.perform(post("/api/learning/assignments/accept").with(user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"assignmentIds\":[%s]}".formatted(ids)));
    }
}
