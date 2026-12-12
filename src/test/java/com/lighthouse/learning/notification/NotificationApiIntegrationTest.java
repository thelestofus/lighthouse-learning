package com.lighthouse.learning.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.support.AbstractIntegrationTest;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@ExtendWith(OutputCaptureExtension.class)
class NotificationApiIntegrationTest extends AbstractIntegrationTest {

    private static final UUID ANA = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID BRUNO = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final String BASE = "/api/learning/notifications";

    @Autowired
    private NotificationService notifications;

    @BeforeEach
    void seedPeople() {
        insertPerson(ANA, "ana@example.invalid");
        insertPerson(BRUNO, "bruno@example.invalid");
    }

    @Test
    void listsOnlyTheCallersOwnNotifications() throws Exception {
        notifications.notify(ANA, "obligation.at-risk", Map.of("courseId", "c-1"), UUID.randomUUID());
        notifications.notify(BRUNO, "obligation.at-risk", Map.of("courseId", "c-2"), UUID.randomUUID());

        mockMvc.perform(get(BASE).with(ana()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].params.courseId").value("c-1"))
                .andExpect(jsonPath("$.items[0].readAt").doesNotExist());
    }

    @Test
    void filtersUnreadAndPaginates() throws Exception {
        notifications.notify(ANA, "t1", Map.of(), UUID.randomUUID());
        notifications.notify(ANA, "t2", Map.of(), UUID.randomUUID());
        String firstId = jdbc.queryForObject("SELECT id::text FROM learning.notification WHERE type = 't1'", String.class);
        mockMvc.perform(post(BASE + "/" + firstId + "/read").with(ana())).andExpect(status().isOk());

        mockMvc.perform(get(BASE).param("unreadOnly", "true").with(ana()))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].type").value("t2"));
        mockMvc.perform(get(BASE).param("size", "1").with(ana()))
                .andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void marksOwnNotificationAsRead() throws Exception {
        notifications.notify(ANA, "t1", Map.of(), UUID.randomUUID());
        String id = jdbc.queryForObject("SELECT id::text FROM learning.notification", String.class);

        mockMvc.perform(post(BASE + "/" + id + "/read").with(ana()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").exists());

        assertThat(jdbc.queryForObject("SELECT read_at IS NOT NULL FROM learning.notification", Boolean.class)).isTrue();
    }

    @Test
    void answersNotFoundWhenMarkingAnotherPersonsNotification() throws Exception {
        notifications.notify(BRUNO, "t1", Map.of(), UUID.randomUUID());
        String id = jdbc.queryForObject("SELECT id::text FROM learning.notification", String.class);

        mockMvc.perform(post(BASE + "/" + id + "/read").with(ana())).andExpect(status().isNotFound());

        assertThat(jdbc.queryForObject("SELECT read_at IS NULL FROM learning.notification", Boolean.class)).isTrue();
        mockMvc.perform(post(BASE + "/" + UUID.randomUUID() + "/read").with(ana())).andExpect(status().isNotFound());
    }

    @Test
    void marksAllOwnUnreadNotificationsAsReadAndLeavesOtherPeoplesUntouched() throws Exception {
        notifications.notify(ANA, "t1", Map.of(), UUID.randomUUID());
        notifications.notify(ANA, "t2", Map.of(), UUID.randomUUID());
        notifications.notify(ANA, "t3", Map.of(), UUID.randomUUID());
        notifications.notify(BRUNO, "t1", Map.of(), UUID.randomUUID());
        String alreadyRead = jdbc.queryForObject("SELECT id::text FROM learning.notification WHERE type = 't3'", String.class);
        mockMvc.perform(post(BASE + "/" + alreadyRead + "/read").with(ana())).andExpect(status().isOk());

        mockMvc.perform(post(BASE + "/read").with(ana()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marked").value(2));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM learning.notification WHERE recipient_person_id = ? AND read_at IS NULL",
                Integer.class, ANA)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM learning.notification WHERE recipient_person_id = ? AND read_at IS NULL",
                Integer.class, BRUNO)).isEqualTo(1);
        mockMvc.perform(post(BASE + "/read").with(ana()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.marked").value(0));
    }

    @Test
    void marksOnlyTheListedOwnNotificationsAsRead() throws Exception {
        notifications.notify(ANA, "t1", Map.of(), UUID.randomUUID());
        notifications.notify(ANA, "t2", Map.of(), UUID.randomUUID());
        notifications.notify(BRUNO, "t1", Map.of(), UUID.randomUUID());
        String own = jdbc.queryForObject("SELECT id::text FROM learning.notification WHERE type = 't1' AND recipient_person_id = ?", String.class, ANA);
        String other = jdbc.queryForObject("SELECT id::text FROM learning.notification WHERE recipient_person_id = ?", String.class, BRUNO);

        mockMvc.perform(post(BASE + "/read").with(ana()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notificationIds\":[\"" + own + "\",\"" + other + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marked").value(1));

        assertThat(jdbc.queryForList("SELECT type FROM learning.notification WHERE recipient_person_id = ? AND read_at IS NULL", String.class, ANA))
                .containsExactly("t2");
        assertThat(jdbc.queryForObject("SELECT read_at IS NULL FROM learning.notification WHERE recipient_person_id = ?", Boolean.class, BRUNO)).isTrue();
    }

    @Test
    void rejectsAnEmptyOrOversizedListOfNotificationsToMarkAsRead() throws Exception {
        mockMvc.perform(post(BASE + "/read").with(ana()).contentType(MediaType.APPLICATION_JSON).content("{\"notificationIds\":[]}"))
                .andExpect(status().isBadRequest());
        String ids = String.join(",", IntStream.range(0, 101).mapToObj(i -> "\"" + UUID.randomUUID() + "\"").toList());
        mockMvc.perform(post(BASE + "/read").with(ana()).contentType(MediaType.APPLICATION_JSON).content("{\"notificationIds\":[" + ids + "]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(BASE + "/read").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mockMvc.perform(post(BASE + "/read").with(asUser("ana@example.invalid", "ROLE_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isForbidden());
    }

    @Test
    void neverNotifiesTwiceForTheSameFact() {
        UUID sourceEvent = UUID.randomUUID();

        notifications.notify(ANA, "t1", Map.of(), sourceEvent);
        notifications.notify(ANA, "t1", Map.of(), sourceEvent);
        notifications.notify(ANA, "t2", Map.of(), sourceEvent);

        assertThat(count("notification")).isEqualTo(2);
    }

    @Test
    void rejectsAPageSizeAboveTheCap() throws Exception {
        mockMvc.perform(get(BASE).param("size", "101").with(ana())).andExpect(status().isBadRequest());
    }

    @Test
    void deniesAnInactivePersonAndLogsTheReason(CapturedOutput output) throws Exception {
        jdbc.update("UPDATE learning.person_directory SET active = false WHERE person_id = ?", ANA);

        mockMvc.perform(get(BASE).with(ana())).andExpect(status().isForbidden());

        assertThat(output.getAll()).contains("\"operation\":\"security.authorization\"").contains("\"reason\":\"inactive_person\"");
    }

    @Test
    void rejectsMissingTokenAndUnknownRole() throws Exception {
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE).with(asUser("ana@example.invalid", "ROLE_GUEST"))).andExpect(status().isForbidden());
    }

    @Test
    void rejectsACallerThatIsNotInThePeopleDirectory() throws Exception {
        mockMvc.perform(get(BASE).with(asUser("stranger@example.invalid", "ROLE_EMPLOYEE"))).andExpect(status().isForbidden());
    }

    private static RequestPostProcessor ana() {
        return asUser("Ana@Example.Invalid", "ROLE_EMPLOYEE");
    }

    private void insertPerson(UUID personId, String emailKey) {
        jdbc.update("""
                INSERT INTO learning.person_directory (person_id, email_key, display_name, active, run_id, updated_at)
                VALUES (?, ?, 'Synthetic Person', true, ?, now())
                """, personId, emailKey, UUID.randomUUID());
    }
}
