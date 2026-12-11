package com.lighthouse.learning.path;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface LearningPathModuleRepository extends JpaRepository<LearningPathModule, LearningPathModule.Key> {

    List<LearningPathModule> findByPathIdInOrderBySequence(Collection<String> pathIds);
}
