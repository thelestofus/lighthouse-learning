package com.lighthouse.learning.request;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

final class RequestSteps {

    private RequestSteps() {
    }

    static List<RequestView.StepView> of(TrainingRequest request, List<RequestView.DecisionView> decisions) {
        return Stream.of(RequestStage.values())
                .map(stage -> step(request, stage, decisions))
                .toList();
    }

    private static RequestView.StepView step(TrainingRequest request, RequestStage stage,
            List<RequestView.DecisionView> decisions) {
        if (stage == RequestStage.FINANCE && !request.isPaid()) {
            return new RequestView.StepView(stage, "skip", null, null);
        }
        Optional<RequestView.DecisionView> decided = decisions.stream().filter(decision -> decision.role() == stage).findFirst();
        return decided
                .map(decision -> new RequestView.StepView(stage, statusOf(decision), decision.decider(), decision.date()))
                .orElseGet(() -> new RequestView.StepView(stage, stage == request.getStage() ? "now" : "locked", null, null));
    }

    private static String statusOf(RequestView.DecisionView decision) {
        return decision.outcome() == DecisionKind.APPROVE ? "done" : "rejected";
    }
}
