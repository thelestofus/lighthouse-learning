package com.lighthouse.learning.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.lighthouse.learning.platform.messaging.EventEnvelope;
import com.lighthouse.learning.platform.messaging.MessagingNames;
import com.lighthouse.learning.platform.persistence.ProcessLockRepository;
import com.lighthouse.learning.support.AbstractIntegrationTest;
import com.lighthouse.learning.support.TestEvents;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class PeopleDirectoryIntegrationTest extends AbstractIntegrationTest {

    private static final String EVENT_TYPE = "compliance.people.updated";
    private static final UUID MANAGER = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID EMPLOYEE = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    private PeopleDirectory directory;

    @Autowired
    private PeopleUpdatedHandler handler;

    @Autowired
    private ProcessLockRepository locks;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private JsonMapper mapper;

    @Test
    void fillsTheProjectionFromAConsumedEvent() {
        deliver(UUID.randomUUID(), T0, "Employee One");

        awaitDirectorySize(2);
        Person employee = directory.personOf("Employee@Example.Invalid").orElseThrow();
        assertThat(employee.personId()).isEqualTo(EMPLOYEE);
        assertThat(employee.displayName()).isEqualTo("Employee One");
        assertThat(employee.managerPersonId()).isEqualTo(MANAGER);
        assertThat(directory.managerOf(EMPLOYEE).orElseThrow().personId()).isEqualTo(MANAGER);
        assertThat(directory.managerOf(MANAGER)).isEmpty();
        assertThat(directory.isDirectReport(MANAGER, EMPLOYEE)).isTrue();
        assertThat(directory.isDirectReport(EMPLOYEE, MANAGER)).isFalse();
        assertThat(directory.directReports(MANAGER)).extracting(Person::personId).containsExactly(EMPLOYEE);
        assertThat(directory.personOf("nobody@example.invalid")).isEmpty();
        assertThat(count("processed_event")).isEqualTo(1);
    }

    @Test
    void changesNothingWhenTheSameEventIsDeliveredTwice(CapturedOutput output) {
        UUID eventId = UUID.randomUUID();
        deliver(eventId, T0, "Employee One");
        awaitDirectorySize(2);

        deliver(eventId, T0, "Employee Renamed");

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(output.getAll()).contains("\"outcome\":\"duplicate\""));
        assertThat(directory.personOf("employee@example.invalid").orElseThrow().displayName()).isEqualTo("Employee One");
        assertThat(count("processed_event")).isEqualTo(1);
    }

    @Test
    void replacesTheContentWithTheNewerRunAndIgnoresAnOlderOne() {
        deliver(UUID.randomUUID(), T0, "Employee One");
        awaitDirectorySize(2);
        deliver(UUID.randomUUID(), T0.plusSeconds(60), "Employee Two");
        awaitName("Employee Two");

        deliver(UUID.randomUUID(), T0.minusSeconds(60), "Employee Stale");

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(count("processed_event")).isEqualTo(3));
        assertThat(directory.personOf("employee@example.invalid").orElseThrow().displayName()).isEqualTo("Employee Two");
        assertThat(count("person_directory")).isEqualTo(2);
    }

    @Test
    void returnsOnlyActiveManagersAndActiveDirectReports() {
        UUID inactiveReport = UUID.fromString("00000000-0000-0000-0000-0000000000c3");
        insertPerson(MANAGER, "manager@example.invalid", true, null);
        insertPerson(EMPLOYEE, "employee@example.invalid", true, MANAGER);
        insertPerson(inactiveReport, "gone@example.invalid", false, MANAGER);

        assertThat(directory.directReports(MANAGER)).extracting(Person::personId).containsExactly(EMPLOYEE);
        assertThat(directory.isDirectReport(MANAGER, inactiveReport)).isFalse();
        assertThat(directory.isDirectReport(MANAGER, EMPLOYEE)).isTrue();

        jdbc.update("UPDATE learning.person_directory SET active = false WHERE person_id = ?", MANAGER);

        assertThat(directory.managerOf(EMPLOYEE)).isEmpty();
    }

    @Test
    void storesTheEmailKeyLowercasedAndTrimmed() {
        String payload = """
                {"runId":"%s","referenceDate":"2026-12-01","people":[
                {"personId":"%s","emailKey":"  Mixed.Case@Example.Invalid ","displayName":"Mixed","active":true,\
                "category":"Junior","primaryBu":"BU1","managerPersonId":null}]}""".formatted(UUID.randomUUID(), EMPLOYEE);
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, EVENT_TYPE, TestEvents.complianceEvent(UUID.randomUUID(), EVENT_TYPE, T0, payload));

        awaitDirectorySize(1);

        assertThat(jdbc.queryForObject("SELECT email_key FROM learning.person_directory", String.class))
                .isEqualTo("mixed.case@example.invalid");
    }

    @Test
    void ignoresAnEmptySnapshotWithAWarning(CapturedOutput output) {
        deliver(UUID.randomUUID(), T0, "Employee One");
        awaitDirectorySize(2);
        String empty = "{\"runId\":\"" + UUID.randomUUID() + "\",\"referenceDate\":\"2026-12-01\",\"people\":[]}";

        rabbit.send(MessagingNames.EVENTS_EXCHANGE, EVENT_TYPE,
                TestEvents.complianceEvent(UUID.randomUUID(), EVENT_TYPE, T0.plusSeconds(60), empty));

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(output.getAll())
                .contains("\"reason\":\"empty_snapshot\"").contains("\"outcome\":\"rejected\""));
        assertThat(count("person_directory")).isEqualTo(2);
    }

    @Test
    void serializesConcurrentSnapshotsOnTheDirectoryLock() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> older = transactions.execute(status -> {
                locks.lockPeopleDirectory();
                Future<?> blocked = executor.submit(() -> applySnapshot(T0.plusSeconds(60), "Employee Newer"));
                await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(8)).until(() -> !blocked.isDone());
                return executor.submit(() -> applySnapshot(T0, "Employee Older"));
            });
            older.get(30, TimeUnit.SECONDS);
        } finally {
            executor.shutdown();
            executor.awaitTermination(30, TimeUnit.SECONDS);
        }

        assertThat(directory.personOf("employee@example.invalid").orElseThrow().displayName()).isEqualTo("Employee Newer");
    }

    private void applySnapshot(Instant occurredAt, String employeeName) {
        String payload = TestEvents.peoplePayload(UUID.randomUUID(), MANAGER, EMPLOYEE, employeeName);
        EventEnvelope envelope = new EventEnvelope(UUID.randomUUID(), EVENT_TYPE, 1, occurredAt, "compliance", "corr-12345678",
                mapper.readTree(payload));
        transactions.executeWithoutResult(status -> handler.handle(envelope));
    }

    private void insertPerson(UUID personId, String emailKey, boolean active, UUID managerId) {
        jdbc.update("""
                INSERT INTO learning.person_directory (person_id, email_key, display_name, active, manager_person_id, run_id, updated_at)
                VALUES (?, ?, 'Synthetic Person', ?, ?, ?, now())
                """, personId, emailKey, active, managerId, UUID.randomUUID());
    }

    private void deliver(UUID eventId, Instant occurredAt, String employeeName) {
        String payload = TestEvents.peoplePayload(UUID.randomUUID(), MANAGER, EMPLOYEE, employeeName);
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, EVENT_TYPE, TestEvents.complianceEvent(eventId, EVENT_TYPE, occurredAt, payload));
    }

    private void awaitDirectorySize(int size) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(count("person_directory")).isEqualTo(size));
    }

    private void awaitName(String name) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(
                directory.directReports(MANAGER)).extracting(Person::displayName).isEqualTo(List.of(name)));
    }
}
