package com.lighthouse.learning.admin;

import com.lighthouse.learning.platform.web.ApiException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

record UtcRange(Timestamp start, Timestamp end) {

    private static final int MAX_DAYS = 92;

    static UtcRange of(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) throw ApiException.badRequest("The start date must not be after the end date.");
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) throw ApiException.badRequest("The range must not exceed 92 days.");
        return new UtcRange(Timestamp.from(from.atStartOfDay(ZoneOffset.UTC).toInstant()),
                Timestamp.from(to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()));
    }
}
