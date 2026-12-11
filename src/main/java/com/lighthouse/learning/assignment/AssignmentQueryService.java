package com.lighthouse.learning.assignment;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.web.PageView;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AssignmentQueryService {

    private final AssignmentRepository assignments;
    private final AssignmentViewAssembler assembler;
    private final PeopleDirectory directory;

    @Transactional(readOnly = true)
    public PageView<AssignmentView> mine(UUID personId, int page, int size) {
        return toView(assignments.findByPersonId(personId, pageable(page, size)));
    }

    @Transactional(readOnly = true)
    public PageView<AssignmentView> team(UUID managerPersonId, int page, int size) {
        List<UUID> reports = directory.directReports(managerPersonId).stream().map(Person::personId).toList();
        Pageable pageable = pageable(page, size);
        return toView(reports.isEmpty() ? Page.empty(pageable) : assignments.findByPersonIdIn(reports, pageable));
    }

    @Transactional(readOnly = true)
    public PageView<AssignmentView> all(int page, int size) {
        return toView(assignments.findAll(pageable(page, size)));
    }

    private PageView<AssignmentView> toView(Page<Assignment> found) {
        return PageView.of(found, assembler.assemble(found.getContent()));
    }

    private static Pageable pageable(int page, int size) {
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "assignmentId"));
    }
}
