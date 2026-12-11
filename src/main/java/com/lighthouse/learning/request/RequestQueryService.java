package com.lighthouse.learning.request;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.PageView;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RequestQueryService {

    private final TrainingRequestRepository requests;
    private final RequestViewAssembler assembler;
    private final RequestAccess access;
    private final PeopleDirectory directory;
    private final ApproverService approvers;

    @Transactional(readOnly = true)
    public PageView<RequestView> mine(UUID personId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "requestId"));
        return toView(requests.findByRequesterPersonId(personId, pageable));
    }

    @Transactional(readOnly = true)
    public RequestView get(LighthouseRole role, Person viewer, String requestId) {
        TrainingRequest request = requests.findById(requestId)
                .filter(found -> access.canView(role, viewer, found))
                .orElseThrow(() -> ApiException.notFound("Request not found."));
        return assembler.assemble(request);
    }

    @Transactional(readOnly = true)
    public RequestView current(String requestId) {
        return assembler.assemble(requests.findById(requestId).orElseThrow(DecisionScope::requestNotFound));
    }

    @Transactional(readOnly = true)
    public PageView<RequestView> approvals(LighthouseRole role, Person viewer, boolean decided, int page, int size) {
        RequestStage stage = RequestStage.forRole(role).orElseThrow(() -> new AccessDeniedException("No approval stage for the role"));
        Sort sort = Sort.by(decided ? Sort.Direction.DESC : Sort.Direction.ASC, "updatedAt", "requestId");
        Pageable pageable = PageRequest.of(page, size, sort);
        if (stage != RequestStage.MANAGER && !approvers.isApprover(stage, viewer.personId())) {
            return toView(Page.empty(pageable));
        }
        return toView(decided ? decidedAt(stage, viewer, pageable) : pendingAt(stage, viewer, pageable));
    }

    private Page<TrainingRequest> pendingAt(RequestStage stage, Person viewer, Pageable pageable) {
        if (stage != RequestStage.MANAGER) {
            return requests.findPendingAt(stage, pageable);
        }
        List<UUID> reports = directory.directReports(viewer.personId()).stream().map(Person::personId).toList();
        return reports.isEmpty() ? Page.empty(pageable) : requests.findPendingAtFor(stage, reports, pageable);
    }

    private Page<TrainingRequest> decidedAt(RequestStage stage, Person viewer, Pageable pageable) {
        return stage == RequestStage.MANAGER
                ? requests.findDecidedAtBy(stage, viewer.personId(), pageable)
                : requests.findDecidedAt(stage, pageable);
    }

    private PageView<RequestView> toView(Page<TrainingRequest> found) {
        return PageView.of(found, assembler.assemble(found.getContent()));
    }
}
