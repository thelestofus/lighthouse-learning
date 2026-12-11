package com.lighthouse.learning.request;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ApproverService {

    private final ApproverRepository approvers;
    private final PeopleDirectory directory;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public ApproversView view() {
        return new ApproversView(approversOf(RequestStage.TRAINING), approversOf(RequestStage.FINANCE));
    }

    @Transactional(readOnly = true)
    public List<UUID> approversOf(RequestStage stage) {
        return approvers.findByStage(stage).stream().map(Approver::getPersonId).sorted().toList();
    }

    @Transactional(readOnly = true)
    public boolean isApprover(RequestStage stage, UUID personId) {
        return approvers.existsByStageAndPersonId(stage, personId);
    }

    @Transactional
    public ApproversView replace(AuthenticatedUser user, ApproversView requested) {
        OperationLog operation = OperationLog.start(log, "approvers.replace");
        requireActivePeople(requested.training());
        requireActivePeople(requested.finance());
        replaceStage(RequestStage.TRAINING, requested.training());
        replaceStage(RequestStage.FINANCE, requested.finance());
        audit.record(user, "approvers.replace", "approvers", "all", "success", Map.of(
                "training", String.valueOf(requested.training().size()),
                "finance", String.valueOf(requested.finance().size())));
        operation.success(Map.of("count", requested.training().size() + requested.finance().size()));
        return view();
    }

    private void replaceStage(RequestStage stage, Collection<UUID> personIds) {
        approvers.deleteAll(approvers.findByStage(stage));
        approvers.flush();
        approvers.saveAll(personIds.stream().distinct().map(personId -> new Approver(stage, personId)).toList());
    }

    private void requireActivePeople(Collection<UUID> personIds) {
        Map<UUID, Person> known = directory.peopleOf(personIds);
        boolean allActive = personIds.stream().allMatch(id -> known.containsKey(id) && known.get(id).active());
        if (!allActive) {
            throw ApiException.badRequest("Every approver must be an active person in the directory.");
        }
    }
}
