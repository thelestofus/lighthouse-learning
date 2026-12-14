package com.lighthouse.learning.reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class ReminderIntegrationTest extends AbstractRequestIntegrationTest {

    private static final UUID SECOND_REPORT = UUID.fromString("00000000-0000-0000-0000-0000000000e3");
    private static final String DEADLINE = "2026-12-18";
    private static final String DUE_BY = "2026-12-19";

    @BeforeEach
    void seedTeam() {
        insertPerson(SECOND_REPORT, "second.employee@example.invalid", MANAGER);
        complianceHasOpenCourse(EMPLOYEE, FREE_COURSE, DEADLINE);
        complianceHasOpenCourse(SECOND_REPORT, FREE_COURSE, DEADLINE);
    }

    @Test
    void sendsFiftyThreeOverdueRemindersInTwoBatchesAndSkipsRepeats() throws Exception {
        seedOverdueTeam(53);
        sendOverdue(manager(), "first-batch", 53).andExpect(status().isCreated())
                .andExpect(jsonPath("$.sent").value(53)).andExpect(jsonPath("$.batches").value(2));
        sendOverdue(manager(), "first-batch", 53).andExpect(status().isCreated()).andExpect(jsonPath("$.sent").value(53));
        sendOverdue(manager(), "another-batch", 53).andExpect(status().isCreated())
                .andExpect(jsonPath("$.sent").value(0)).andExpect(jsonPath("$.alreadyNotified").value(53));
        assertThat(count("notification")).isEqualTo(53);
        assertThat(count("reminder")).isEqualTo(2);
        assertThat(auditCount("REMINDER_SENT")).isEqualTo(2);
        assertThat(jdbc.queryForList("SELECT count(*) FROM learning.reminder_recipient GROUP BY reminder_id", Integer.class))
                .containsExactlyInAnyOrder(50, 3);
    }

    @Test
    void skipsPreviousIndividualSendsAndRefusesAnUnexpectedScope() throws Exception {
        send(manager(), "first-employee", DUE_BY, recipient(EMPLOYEE, DEADLINE)).andExpect(status().isCreated());
        seedOverdueTeam(2);
        sendOverdue(employee(), "employee-batch", 2).andExpect(status().isForbidden());
        sendOverdue(manager(), "wrong-count", 1).andExpect(status().isConflict());
        sendOverdue(manager(), "send-others", 2).andExpect(status().isCreated())
                .andExpect(jsonPath("$.sent").value(1)).andExpect(jsonPath("$.alreadyNotified").value(1));
        assertThat(count("notification")).isEqualTo(2);
    }

    @Test
    void rollsBackTheEntireOverdueSendIfThereIsOnlyQuotaForOneBatch() throws Exception {
        for (int index = 0; index < 4; index++) {
            send(manager(), "previous-" + index, "2026-12-20", recipient(EMPLOYEE, DEADLINE)).andExpect(status().isCreated());
        }
        seedOverdueTeam(53);
        sendOverdue(manager(), "over-quota", 53).andExpect(status().isTooManyRequests());
        assertThat(count("notification")).isEqualTo(4);
        assertThat(count("reminder")).isEqualTo(4);
    }

    @Test
    void sendsOnlyTheRemainingFortyThreeAndExcludesCoursesThatAreNotOverdue() throws Exception {
        List<UUID> team = seedOverdueTeam(53);
        String[] previous = team.stream().limit(10).map(id -> recipient(id, "2026-01-01")).toArray(String[]::new);
        send(manager(), "previous-ten", DUE_BY, previous).andExpect(status().isCreated());
        sendOverdue(manager(), "remaining-team", 53).andExpect(status().isCreated())
                .andExpect(jsonPath("$.sent").value(43)).andExpect(jsonPath("$.alreadyNotified").value(10))
                .andExpect(jsonPath("$.batches").value(1));
        assertThat(count("notification")).isEqualTo(53);
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT person_id) FROM learning.reminder_recipient", Integer.class))
                .isEqualTo(53);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM learning.reminder_recipient WHERE courses LIKE '%OTHER%'", Integer.class))
                .isZero();
    }

    @Test
    void stopsWhenObligationsChangeBetweenTeamAndPersonQueries() throws Exception {
        seedOverdueTeam(2);
        complianceHasOpenCourse(SECOND_REPORT, FREE_COURSE, DEADLINE);
        sendOverdue(manager(), "changed-team", 2).andExpect(status().isConflict());
        assertThat(count("notification")).isZero();
    }

    private List<UUID> seedOverdueTeam(int size) {
        List<UUID> ids = new ArrayList<>(List.of(EMPLOYEE, SECOND_REPORT));
        while (ids.size() < size) {
            UUID id = UUID.randomUUID();
            insertPerson(id, id + "@example.invalid", MANAGER);
            ids.add(id);
        }
        List<String> rows = new ArrayList<>();
        for (UUID id : ids) {
            rows.add("""
                    {"id":"%s","overdueCount":1}""".formatted(id));
            STUBS.reply(compliancePath(id), 200, """
                    {"obligations":[{"courseId":"%s","state":"Non-Compliant","dueDate":"2026-01-01"},
                    {"courseId":"OTHER","state":"At Risk","dueDate":"2026-12-18"}]}""".formatted(FREE_COURSE), Map.of());
        }
        STUBS.reply("/api/compliance/team", 200, """
                {"rows":[%s]}""".formatted(String.join(",", rows)), Map.of());
        return ids;
    }

    private ResultActions sendOverdue(RequestPostProcessor user, String key, int expectedPeople) throws Exception {
        return mockMvc.perform(post("/api/learning/reminders/overdue").with(user).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"dueBy":"%s","message":"Please finish it","expectedPeople":%d}""".formatted(DUE_BY, expectedPeople)));
    }

    @Test
    void notifiesOnlyTheRecipientsLeftInTheRequest() throws Exception {
        send(manager(), "key-send-0001", DUE_BY, recipient(EMPLOYEE, DEADLINE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.recipients.length()").value(1))
                .andExpect(jsonPath("$.recipients[0].personId").value(EMPLOYEE.toString()))
                .andExpect(jsonPath("$.recipients[0].courseIds[0]").value(FREE_COURSE))
                .andExpect(jsonPath("$.message").value("Please finish it"));

        assertPersonalNotice(EMPLOYEE, "REMINDER", employee());
        assertThat(notifications(SECOND_REPORT, "REMINDER")).isZero();
        assertThat(count("reminder")).isEqualTo(1);
        assertThat(count("reminder_recipient")).isEqualTo(1);
        assertThat(auditCount("REMINDER_SENT")).isEqualTo(1);
    }

    @Test
    void answers404AndSendsNothingWhenARecipientIsOutsideTheTeam() throws Exception {
        send(manager(), "key-outside-1", DUE_BY, recipient(EMPLOYEE, DEADLINE), recipient(OTHER_EMPLOYEE, DEADLINE))
                .andExpect(status().isNotFound());

        assertThat(count("reminder")).isZero();
        assertThat(count("notification")).isZero();
    }

    @Test
    void rejectsTheSixthReminderInAnHourWithRetryAfterAndSendsNothing() throws Exception {
        for (int index = 1; index <= 5; index++) {
            send(manager(), "key-quota-000" + index, DUE_BY, recipient(EMPLOYEE, DEADLINE)).andExpect(status().isCreated());
        }

        send(manager(), "key-quota-0006", DUE_BY, recipient(EMPLOYEE, DEADLINE))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        assertThat(count("reminder")).isEqualTo(5);
        assertThat(notifications(EMPLOYEE, "REMINDER")).isEqualTo(5);
    }

    @RepeatedTest(10)
    void acceptsExactlyFiveOfTenConcurrentSends() throws Exception {
        CyclicBarrier start = new CyclicBarrier(10);
        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            List<Future<Integer>> attempts = new ArrayList<>();
            for (int index = 0; index < 10; index++) {
                String key = "key-parallel-" + index;
                attempts.add(pool.submit(() -> {
                    start.await();
                    return send(manager(), key, DUE_BY, recipient(EMPLOYEE, DEADLINE)).andReturn().getResponse().getStatus();
                }));
            }
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> attempt : attempts) {
                statuses.add(attempt.get());
            }
            assertThat(statuses.stream().filter(status -> status == 201).count()).isEqualTo(5);
            assertThat(statuses.stream().filter(status -> status == 429).count()).isEqualTo(5);
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("reminder")).isEqualTo(5);
    }

    @Test
    void rejectsMoreThanFiftyRecipients() throws Exception {
        String[] recipients = IntStream.range(0, 51).mapToObj(index -> recipient(UUID.randomUUID(), DEADLINE)).toArray(String[]::new);

        send(manager(), "key-many-0001", DUE_BY, recipients).andExpect(status().isBadRequest());

        assertThat(count("reminder")).isZero();
    }

    @Test
    void replayingTheSameKeyReturnsTheSameReminderWithoutANewNotification() throws Exception {
        String first = send(manager(), "key-replay-001", DUE_BY, recipient(EMPLOYEE, DEADLINE), recipient(SECOND_REPORT, DEADLINE))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String second = send(manager(), "key-replay-001", DUE_BY, recipient(EMPLOYEE, DEADLINE), recipient(SECOND_REPORT, DEADLINE))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<String>read(second, "$.id")).isEqualTo(JsonPath.<String>read(first, "$.id"));
        assertThat(count("reminder")).isEqualTo(1);
        assertThat(notifications(EMPLOYEE, "REMINDER")).isEqualTo(1);
        assertThat(notifications(SECOND_REPORT, "REMINDER")).isEqualTo(1);
    }

    @Test
    void answers409WithTheDifferencesWhenADeadlineChangedSincePreview() throws Exception {
        send(manager(), "key-changed-01", DUE_BY, recipient(EMPLOYEE, "2026-12-10"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/state-changed"))
                .andExpect(jsonPath("$.differences.length()").value(1))
                .andExpect(jsonPath("$.differences[0].personId").value(EMPLOYEE.toString()))
                .andExpect(jsonPath("$.differences[0].courseId").value(FREE_COURSE))
                .andExpect(jsonPath("$.differences[0].expectedDeadline").value("2026-12-10"))
                .andExpect(jsonPath("$.differences[0].currentDeadline").value(DEADLINE));

        assertThat(count("reminder")).isZero();
        assertThat(count("notification")).isZero();
    }

    @Test
    void answers409WhenACourseIsNoLongerDueByTheRequestedDate() throws Exception {
        send(manager(), "key-notdue-001", "2026-12-17", recipient(EMPLOYEE, DEADLINE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.differences[0].expectedDeadline").value(DEADLINE))
                .andExpect(jsonPath("$.differences[0].currentDeadline").doesNotExist());

        assertThat(count("reminder")).isZero();
    }

    @Test
    void forwardsTheCallersTokenToCompliance() throws Exception {
        send(manager(), "key-token-0001", DUE_BY, recipient(EMPLOYEE, DEADLINE)).andExpect(status().isCreated());

        assertThat(STUBS.received(compliancePath(EMPLOYEE)).get(0).header("Authorization")).isEqualTo("Bearer token");
    }

    @Test
    void listsOnlyTheRemindersSentByTheCaller() throws Exception {
        send(manager(), "key-list-00001", DUE_BY, recipient(EMPLOYEE, DEADLINE)).andExpect(status().isCreated());
        insertForeignReminder();

        mockMvc.perform(get("/api/learning/reminders/sent").with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].recipients[0].personId").value(EMPLOYEE.toString()));
        mockMvc.perform(get("/api/learning/reminders/sent").with(otherManager()))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void deniesNonManagersAndMissingTokens() throws Exception {
        send(employee(), "key-denied-001", DUE_BY, recipient(EMPLOYEE, DEADLINE)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/learning/reminders/sent").with(employee())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/learning/reminders/sent")).andExpect(status().isUnauthorized());
    }

    private void insertForeignReminder() {
        UUID reminderId = UUID.randomUUID();
        jdbc.update("INSERT INTO learning.reminder (id, manager_person_id, message, due_by, created_at, idempotency_key) "
                + "VALUES (?, ?, 'Other', '2026-12-19', now(), 'foreign-key-1')", reminderId, OTHER_MANAGER);
        jdbc.update("INSERT INTO learning.reminder_recipient (reminder_id, person_id, courses) VALUES (?, ?, '[\"C-FREE\"]')",
                reminderId, OTHER_EMPLOYEE);
    }

    private int auditCount(String action) {
        Integer total = jdbc.queryForObject("SELECT count(*) FROM learning.audit_event WHERE action = ?", Integer.class, action);
        return total == null ? 0 : total;
    }

    private void complianceHasOpenCourse(UUID personId, String courseId, String deadline) {
        String body = "{\"obligations\":[{\"courseId\":\"%s\",\"dueDate\":\"%s\",\"completedOn\":null,\"state\":\"DUE_SOON\"}]}"
                .formatted(courseId, deadline);
        STUBS.reply(compliancePath(personId), 200, body, Map.of());
    }

    private static String compliancePath(UUID personId) {
        return "/api/compliance/team/" + personId;
    }

    private static String recipient(UUID personId, String expectedDeadline) {
        return "{\"personId\":\"%s\",\"courseIds\":[\"%s\"],\"expectedDeadlines\":{\"%s\":\"%s\"}}"
                .formatted(personId, FREE_COURSE, FREE_COURSE, expectedDeadline);
    }

    private ResultActions send(RequestPostProcessor user, String idempotencyKey, String dueBy, String... recipients) throws Exception {
        String body = "{\"dueBy\":\"%s\",\"message\":\"Please finish it\",\"recipients\":[%s]}"
                .formatted(dueBy, String.join(",", List.of(recipients)));
        return mockMvc.perform(post("/api/learning/reminders").with(user).header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
