package com.lighthouse.learning.platform.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface ProcessLockRepository extends JpaRepository<ProcessLock, String> {

    String PEOPLE_DIRECTORY = "people-directory";

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProcessLock> findByName(String name);

    default void lockPeopleDirectory() {
        findByName(PEOPLE_DIRECTORY).orElseThrow(() -> new IllegalStateException("Process lock " + PEOPLE_DIRECTORY + " is missing"));
    }
}
