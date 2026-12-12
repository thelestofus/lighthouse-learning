package com.lighthouse.learning.assistant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.lighthouse.learning.admin.AiPolicy;
import java.util.List;

record InvestigationRequest(String question, @JsonInclude(JsonInclude.Include.NON_EMPTY) List<HistoryTurn> history, AiPolicy policy) {
}
