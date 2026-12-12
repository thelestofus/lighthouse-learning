package com.lighthouse.learning.admin;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.support.AbstractIntegrationTest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class AiFeedbackIntegrationTest extends AbstractIntegrationTest {

    private static final String FEEDBACK = "/api/learning/admin/ai/feedback";

    private record Row(String askedAt, String role, Integer prompt, Integer policy, String outcome, String verdict, String reason,
            String preview) {
    }

    @Test
    void reportsTotalsVersionsAndTheMissesWithTheirAnswers() throws Exception {
        UUID conversation = conversation();
        insert(new Row("2026-12-01T09:00:00Z", "employee", 2, 1, "answered", "up", null, "Up v2"), turn(conversation, 1, "Fine"));
        insert(new Row("2026-12-01T10:00:00Z", "employee", 2, 1, "answered", "down", "wrong_data", "Down v2"),
                turn(conversation, 2, "a".repeat(400)));
        insert(new Row("2026-12-01T11:00:00Z", "employee", 1, 1, "answered", null, null, "Unrated v1"), turn(conversation, 3, "Ok"));
        insert(new Row("2026-12-01T12:00:00Z", "employee", 2, 1, "failed", null, null, "Failed v2"), null);
        insert(new Row("2026-12-01T13:00:00Z", "employee", 2, 1, "refused", "down", null, "Refused v2"),
                turn(conversation, 4, "Out of scope"));
        insert(new Row("2026-12-01T14:00:00Z", "employee", null, null, "answered", "up", null, "Before versions"), null);
        insert(new Row("2026-12-01T15:00:00Z", "employee", 2, 1, "rate_limited", null, null, "Busy"), null);
        insert(new Row("2026-12-01T16:00:00Z", "employee", 2, 3, "answered", "up", null, "Up policy 3"), null);
        insert(new Row("2026-12-02T08:00:00Z", "manager", 1, 0, "answered", "down", "slow", "Manager slow"), null);
        insert(new Row("2026-11-30T23:59:59Z", "employee", 2, 1, "failed", null, null, "Before range"), null);
        insert(new Row("2026-12-03T00:00:00Z", "employee", 2, 1, "failed", null, null, "After range"), null);

        mockMvc.perform(get(FEEDBACK).param("from", "2026-12-01").param("to", "2026-12-02").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("2026-12-01"))
                .andExpect(jsonPath("$.to").value("2026-12-02"))
                .andExpect(jsonPath("$.totals.answered").value(6))
                .andExpect(jsonPath("$.totals.up").value(3))
                .andExpect(jsonPath("$.totals.down").value(3))
                .andExpect(jsonPath("$.totals.failed").value(2))
                .andExpect(jsonPath("$.byVersion.length()").value(5))
                .andExpect(jsonPath("$.byVersion[0].role").value("employee"))
                .andExpect(jsonPath("$.byVersion[0].promptRevision").value(2))
                .andExpect(jsonPath("$.byVersion[0].policyRevision").value(3))
                .andExpect(jsonPath("$.byVersion[0].answered").value(1))
                .andExpect(jsonPath("$.byVersion[0].up").value(1))
                .andExpect(jsonPath("$.byVersion[1].promptRevision").value(2))
                .andExpect(jsonPath("$.byVersion[1].policyRevision").value(1))
                .andExpect(jsonPath("$.byVersion[1].answered").value(2))
                .andExpect(jsonPath("$.byVersion[1].up").value(1))
                .andExpect(jsonPath("$.byVersion[1].down").value(2))
                .andExpect(jsonPath("$.byVersion[1].failed").value(2))
                .andExpect(jsonPath("$.byVersion[2].promptRevision").value(1))
                .andExpect(jsonPath("$.byVersion[2].answered").value(1))
                .andExpect(jsonPath("$.byVersion[2].up").value(0))
                .andExpect(jsonPath("$.byVersion[3].promptRevision").value(nullValue()))
                .andExpect(jsonPath("$.byVersion[3].policyRevision").value(nullValue()))
                .andExpect(jsonPath("$.byVersion[3].up").value(1))
                .andExpect(jsonPath("$.byVersion[4].role").value("manager"))
                .andExpect(jsonPath("$.byVersion[4].policyRevision").value(0))
                .andExpect(jsonPath("$.byVersion[4].down").value(1))
                .andExpect(jsonPath("$.items.length()").value(4))
                .andExpect(jsonPath("$.items[0].questionPreview").value("Manager slow"))
                .andExpect(jsonPath("$.items[0].askedAt").value("2026-12-02T08:00:00Z"))
                .andExpect(jsonPath("$.items[0].role").value("manager"))
                .andExpect(jsonPath("$.items[0].tier").value("standard"))
                .andExpect(jsonPath("$.items[0].model").value("gpt-test"))
                .andExpect(jsonPath("$.items[0].promptRevision").value(1))
                .andExpect(jsonPath("$.items[0].policyRevision").value(0))
                .andExpect(jsonPath("$.items[0].outcome").value("answered"))
                .andExpect(jsonPath("$.items[0].verdict").value("down"))
                .andExpect(jsonPath("$.items[0].reason").value("slow"))
                .andExpect(jsonPath("$.items[0].answerPreview").value(nullValue()))
                .andExpect(jsonPath("$.items[1].questionPreview").value("Refused v2"))
                .andExpect(jsonPath("$.items[1].outcome").value("refused"))
                .andExpect(jsonPath("$.items[1].reason").value(nullValue()))
                .andExpect(jsonPath("$.items[1].answerPreview").value("Out of scope"))
                .andExpect(jsonPath("$.items[2].questionPreview").value("Failed v2"))
                .andExpect(jsonPath("$.items[2].verdict").value(nullValue()))
                .andExpect(jsonPath("$.items[2].answerPreview").value(nullValue()))
                .andExpect(jsonPath("$.items[3].questionPreview").value("Down v2"))
                .andExpect(jsonPath("$.items[3].reason").value("wrong_data"))
                .andExpect(jsonPath("$.items[3].answerPreview").value("a".repeat(300)))
                .andExpect(jsonPath("$.items[0].personId").doesNotExist())
                .andExpect(jsonPath("$.items[0].conversationId").doesNotExist());
    }

    @Test
    void capsTheItemsAtTheTwentyNewest() throws Exception {
        for (int index = 0; index < 25; index++) {
            insert(new Row(Instant.parse("2026-12-01T00:00:00Z").plusSeconds(index * 60L).toString(), "employee", 1, 0, "failed",
                    null, null, "Miss " + index), null);
        }

        mockMvc.perform(get(FEEDBACK).param("from", "2026-12-01").param("to", "2026-12-01").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.failed").value(25))
                .andExpect(jsonPath("$.items.length()").value(20))
                .andExpect(jsonPath("$.items[0].questionPreview").value("Miss 24"))
                .andExpect(jsonPath("$.items[19].questionPreview").value("Miss 5"));
    }

    @Test
    void returnsAnEmptyReportForAQuietRange() throws Exception {
        mockMvc.perform(get(FEEDBACK).param("from", "2026-10-01").param("to", "2026-12-31").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.answered").value(0))
                .andExpect(jsonPath("$.totals.failed").value(0))
                .andExpect(jsonPath("$.byVersion.length()").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void rejectsAnInvalidRange() throws Exception {
        mockMvc.perform(get(FEEDBACK).param("from", "2026-12-02").param("to", "2026-12-01").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The start date must not be after the end date."));
        mockMvc.perform(get(FEEDBACK).param("from", "2026-10-01").param("to", "2027-01-01").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The range must not exceed 92 days."));
        mockMvc.perform(get(FEEDBACK).param("from", "2026-12-01").with(admin())).andExpect(status().isBadRequest());
        mockMvc.perform(get(FEEDBACK).param("from", "01/12/2026").param("to", "2026-12-02").with(admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void restrictsTheReportToAdmins() throws Exception {
        mockMvc.perform(get(FEEDBACK).param("from", "2026-12-01").param("to", "2026-12-01")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(FEEDBACK).param("from", "2026-12-01").param("to", "2026-12-01")
                .with(asUser("t@example.invalid", "ROLE_TRAINING"))).andExpect(status().isForbidden());
        mockMvc.perform(get(FEEDBACK).param("from", "2026-12-01").param("to", "2026-12-01")
                .with(asUser("e@example.invalid", "ROLE_EMPLOYEE"))).andExpect(status().isForbidden());
    }

    private UUID conversation() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO learning.assistant_conversation (id, owner_person_id, title, created_at, updated_at) "
                + "VALUES (?, ?, 'Title', now(), now())", id, UUID.randomUUID());
        return id;
    }

    private UUID turn(UUID conversation, int sequence, String answer) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO learning.assistant_turn (id, conversation_id, sequence, question, answer, asked_at) "
                + "VALUES (?, ?, ?, 'Question', ?, now())", id, conversation, sequence,
                "{\"investigationId\":\"inv\",\"answer\":\"" + answer + "\",\"evidence\":[]}");
        return id;
    }

    private void insert(Row row, UUID turnId) {
        jdbc.update("""
                INSERT INTO learning.assistant_usage (id, turn_id, role, asked_at, mode, tier, model, outcome, question_preview,
                    prompt_revision, policy_revision, verdict, verdict_reason, verdict_at)
                VALUES (?, ?, ?, ?, 'model', 'standard', 'gpt-test', ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), turnId, row.role(), Timestamp.from(Instant.parse(row.askedAt())), row.outcome(), row.preview(),
                row.prompt(), row.policy(), row.verdict(), row.reason(), row.verdict() == null ? null : Timestamp.from(Instant.now()));
    }

    private static RequestPostProcessor admin() {
        return asUser("operator", "ROLE_ADMIN");
    }
}
