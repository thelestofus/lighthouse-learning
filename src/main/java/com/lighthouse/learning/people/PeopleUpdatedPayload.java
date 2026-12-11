package com.lighthouse.learning.people;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

record PeopleUpdatedPayload(UUID runId, LocalDate referenceDate, List<Person> people) {
}
