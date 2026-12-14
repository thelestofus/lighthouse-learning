package com.lighthouse.learning.assistant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.lighthouse.learning.admin.AiPolicy;
import java.util.List;
import java.util.UUID;

record InvestigationRequest(String question, @JsonInclude(JsonInclude.Include.NON_EMPTY) List<HistoryTurn> history, AiPolicy policy,
        @JsonInclude(JsonInclude.Include.NON_NULL) UUID scenarioId, @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean spoken) {
}
