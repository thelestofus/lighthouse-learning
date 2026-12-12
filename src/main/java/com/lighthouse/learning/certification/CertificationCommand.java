package com.lighthouse.learning.certification;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

public record CertificationCommand(@NotBlank @Size(max = 200) String name, @NotBlank @Size(max = 200) String issuer,
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate obtainedDate,
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expirationDate,
        @NotNull Boolean roleRelevant, Boolean paid,
        @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal costEur,
        @Size(max = 100) String renewsCertificationId, @Size(max = 500) String evidenceReference,
        @Size(max = 1000) String justification) {
}
