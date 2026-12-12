package com.lighthouse.learning.request;

import com.lighthouse.learning.people.Person;
import java.math.BigDecimal;
import java.time.LocalDate;

record NewRequest(String requestId, Person requester, String courseId, String certificationId, BigDecimal costEur, String justification,
        LocalDate requestDate) {
}
