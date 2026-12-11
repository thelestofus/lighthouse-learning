package com.lighthouse.learning.path;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ModuleCompletionRepository extends JpaRepository<ModuleCompletion, ModuleCompletion.Key> {

    List<ModuleCompletion> findByPersonIdInAndCourseIdIn(Collection<UUID> personIds, Collection<String> courseIds);
}
