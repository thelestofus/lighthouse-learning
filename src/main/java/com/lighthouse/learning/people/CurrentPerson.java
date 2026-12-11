package com.lighthouse.learning.people;

import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.security.ReasonedAccessDeniedException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CurrentPerson {

    private final CurrentUser currentUser;
    private final PeopleDirectory directory;

    public Person require() {
        String email = currentUser.require().email();
        if (email == null) {
            throw new AccessDeniedException("The token carries no email");
        }
        Person person = directory.personOf(email).orElseThrow(() -> new AccessDeniedException("No person for the authenticated user"));
        if (!person.active()) {
            throw new ReasonedAccessDeniedException("The authenticated person is inactive", "inactive_person");
        }
        return person;
    }
}
