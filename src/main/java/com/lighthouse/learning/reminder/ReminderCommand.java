package com.lighthouse.learning.reminder;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ReminderCommand(@NotNull LocalDate dueBy, @NotBlank @Size(min = 1, max = 1000) String message,
        @NotEmpty @Size(max = MAX_RECIPIENTS) List<@Valid @NotNull ReminderRecipientCommand> recipients) {

    static final int MAX_RECIPIENTS = 50;

    List<UUID> personIds() {
        return recipients.stream().map(ReminderRecipientCommand::personId).toList();
    }
}
