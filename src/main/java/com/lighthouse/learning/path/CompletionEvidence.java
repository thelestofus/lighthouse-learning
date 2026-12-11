package com.lighthouse.learning.path;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CompletionEvidence {

    private final ModuleCompletionRepository completions;

    @Transactional(readOnly = true)
    public List<CompletionRecord> ofPeopleForCourses(Collection<UUID> personIds, Collection<String> courseIds) {
        return completions.findByPersonIdInAndCourseIdIn(personIds, courseIds).stream().map(CompletionEvidence::toRecord).toList();
    }

    private static CompletionRecord toRecord(ModuleCompletion completion) {
        return new CompletionRecord(completion.getPersonId(), completion.getCourseId(), completion.getActivityId(),
                completion.getCompletedOn());
    }
}
