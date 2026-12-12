package com.lighthouse.learning.path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.platform.messaging.MessagingNames;
import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import com.lighthouse.learning.support.TestEvents;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PathIntegrationTest extends AbstractRequestIntegrationTest {

    private int delivered;

    @BeforeEach
    void seedPath() {
        List<Map<String, String>> modules = new ArrayList<>();
        for (int index = 1; index <= 5; index++) {
            insertCourse("C-M" + index, "0.00", true);
            modules.add(Map.of("PathID", "LP001", "PathName", "Integrated Development", "ModuleID", "LM0" + index,
                    "CourseID", "C-M" + index, "Mandatory", "True", "Sequence", String.valueOf(index)));
        }
        modules.add(Map.of("PathID", "LP001", "ModuleID", "LM06", "CourseID", FREE_COURSE, "Mandatory", "False", "Sequence", "6"));
        importDataset("LEARNING_PATHS", true, modules);
        importDataset("LEARNING_PATH_ASSIGNMENTS", true, List.of(
                Map.of("PathAssignmentID", "PA1", "PathID", "LP001", "EmployeeEmail", "employee@example.invalid",
                        "AssignedDate", "2026-11-20", "TargetDate", "2026-12-20"),
                Map.of("PathAssignmentID", "PA2", "PathID", "LP001", "EmployeeEmail", "other.employee@example.invalid",
                        "AssignedDate", "2026-11-20", "TargetDate", "2026-12-20"),
                Map.of("PathAssignmentID", "PA3", "PathID", "LP404", "EmployeeEmail", "employee@example.invalid",
                        "AssignedDate", "2026-11-20", "TargetDate", "2026-12-20")));
        delivered = 2;
        awaitEvents(delivered);
    }

    @Test
    void importsPathsAndAssignmentsIdempotently() {
        assertThat(count("learning_path")).isEqualTo(1);
        assertThat(count("learning_path_module")).isEqualTo(6);
        assertThat(count("path_assignment")).isEqualTo(2);

        importDataset("LEARNING_PATH_ASSIGNMENTS", true, List.of(Map.of("PathAssignmentID", "PA1", "PathID", "LP001",
                "EmployeeEmail", "employee@example.invalid", "AssignedDate", "2026-11-20")));
        awaitEvents(++delivered);

        assertThat(count("path_assignment")).isEqualTo(2);
    }

    @Test
    void showsSixtyPercentAfterThreeOfFiveMandatoryModulesCountingDuplicatesOnce() throws Exception {
        complete(EMPLOYEE, "C-M1", "ACT-1");
        complete(EMPLOYEE, "C-M1", "ACT-2");
        complete(EMPLOYEE, "C-M2", "ACT-3");
        complete(EMPLOYEE, "C-M3", "ACT-4");
        complete(EMPLOYEE, FREE_COURSE, "ACT-5");
        complete(OTHER_EMPLOYEE, "C-M5", "ACT-6");
        awaitEvents(delivered);

        mockMvc.perform(get("/api/learning/paths/mine").with(employee())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].pathId").value("LP001"))
                .andExpect(jsonPath("$[0].mandatoryModules").value(5))
                .andExpect(jsonPath("$[0].completedModules").value(3))
                .andExpect(jsonPath("$[0].percent").value(60))
                .andExpect(jsonPath("$[0].status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$[0].modules.length()").value(6))
                .andExpect(jsonPath("$[0].modules[0].completed").value(true))
                .andExpect(jsonPath("$[0].modules[0].completionEvidence.activityId").value("ACT-1"))
                .andExpect(jsonPath("$[0].modules[0].completionEvidence.completedOn").value("2026-12-01"))
                .andExpect(jsonPath("$[0].modules[0].completionEvidence.evidenceCount").value(2))
                .andExpect(jsonPath("$[0].modules[1].completionEvidence.evidenceCount").value(1))
                .andExpect(jsonPath("$[0].modules[3].completed").value(false))
                .andExpect(jsonPath("$[0].modules[3].completionEvidence").doesNotExist());
        assertThat(count("module_completion")).isEqualTo(6);
    }

    @Test
    void ignoresRedeliveredAndIncompleteCompletionEvents() {
        UUID eventId = UUID.randomUUID();
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, "compliance.course.completed",
                TestEvents.complianceEvent(eventId, "compliance.course.completed", Instant.now(), payload(EMPLOYEE, "C-M1", "ACT-1")));
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, "compliance.course.completed",
                TestEvents.complianceEvent(eventId, "compliance.course.completed", Instant.now(), payload(EMPLOYEE, "C-M1", "ACT-1")));
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, "compliance.course.completed", TestEvents.complianceEvent(UUID.randomUUID(),
                "compliance.course.completed", Instant.now(), "{\"personId\":\"%s\",\"courseId\":\"C-M2\"}".formatted(EMPLOYEE)));
        awaitEvents(delivered + 2);

        assertThat(count("module_completion")).isEqualTo(1);
    }

    @Test
    void scopesReadsToOwnTeamAndAll() throws Exception {
        mockMvc.perform(get("/api/learning/paths/team").with(manager())).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].personId").value(EMPLOYEE.toString()));
        mockMvc.perform(get("/api/learning/paths").with(training())).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2));
        mockMvc.perform(get("/api/learning/paths").with(manager())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/learning/paths/team").with(employee())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/learning/paths/mine")).andExpect(status().isUnauthorized());
    }

    private void complete(UUID personId, String courseId, String activityId) {
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, "compliance.course.completed", TestEvents.complianceEvent(UUID.randomUUID(),
                "compliance.course.completed", Instant.now(), payload(personId, courseId, activityId)));
        delivered++;
    }

    private static String payload(UUID personId, String courseId, String activityId) {
        return "{\"personId\":\"%s\",\"emailKey\":\"x@example.invalid\",\"courseId\":\"%s\",\"completedOn\":\"2026-12-01\",\"activityId\":\"%s\"}"
                .formatted(personId, courseId, activityId);
    }
}
