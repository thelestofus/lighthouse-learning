package com.lighthouse.learning.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.function.Supplier;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUsersController {
    private final AdminUsers users;

    @GetMapping
    AdminUsers.Page list(@RequestParam(defaultValue = "0") @Min(0) int offset,
            @RequestParam(defaultValue = "") @Size(max = 100) String search) {
        return directory(() -> users.list(offset, search));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AdminUsers.User create(@Valid @RequestBody AdminUsers.NewAccount input) {
        return directory(() -> users.create(input));
    }

    @PutMapping("/{id}")
    AdminUsers.User update(@PathVariable UUID id, @Valid @RequestBody AdminUsers.Change change) {
        return directory(() -> users.update(id, change));
    }

    private static <T> T directory(Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientException error) {
            throw RealmDirectory.failure(error);
        }
    }
}
