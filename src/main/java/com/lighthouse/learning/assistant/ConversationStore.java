package com.lighthouse.learning.assistant;

import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.PageView;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class ConversationStore {

    private static final int TITLE_MAX_LENGTH = 80;
    private static final int HISTORY_ANSWER_MAX_LENGTH = 8000;

    private final AssistantConversationRepository conversations;
    private final AssistantTurnRepository turns;
    private final JsonMapper mapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<HistoryTurn> history(ConversationOwner owner, UUID conversationId) {
        if (conversationId == null) {
            return List.of();
        }
        AssistantConversation conversation = conversations.findOwned(conversationId, owner.personId(), owner.role())
                .orElseThrow(ConversationStore::notFound);
        List<HistoryTurn> history = new ArrayList<>(turns.findTop6ByConversationIdOrderBySequenceDesc(conversation.getId()).stream()
                .map(turn -> new HistoryTurn(turn.getQuestion(),
                        cut(mapper.readTree(turn.getAnswer()).path("answer").asString(""), HISTORY_ANSWER_MAX_LENGTH)))
                .toList());
        Collections.reverse(history);
        return history;
    }

    public record RecordedTurn(UUID conversationId, UUID turnId) {
    }

    @Transactional
    public RecordedTurn record(ConversationOwner owner, UUID conversationId, String question, String answerJson) {
        Instant now = clock.instant();
        AssistantConversation conversation = conversationId == null
                ? conversations.save(new AssistantConversation(owner, titleOf(question), now))
                : lockedConversation(owner, conversationId);
        int sequence = turns.lastSequence(conversation.getId()) + 1;
        AssistantTurn turn = turns.save(new AssistantTurn(conversation.getId(), sequence, question, answerJson, now));
        conversation.touch(now);
        return new RecordedTurn(conversation.getId(), turn.getId());
    }

    @Transactional(readOnly = true)
    public PageView<ConversationSummaryView> list(ConversationOwner owner, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt", "id"));
        Page<AssistantConversation> found = conversations.list(owner.personId(), owner.role(), pageable);
        return PageView.of(found, found.map(ConversationSummaryView::of).getContent());
    }

    @Transactional(readOnly = true)
    public ConversationView get(ConversationOwner owner, UUID conversationId) {
        AssistantConversation conversation = conversations.findOwned(conversationId, owner.personId(), owner.role())
                .orElseThrow(ConversationStore::notFound);
        List<TurnView> history = turns.findByConversationIdOrderBySequenceAsc(conversation.getId()).stream()
                .map(turn -> new TurnView(turn.getId(), turn.getSequence(), turn.getQuestion(), mapper.readTree(turn.getAnswer()),
                        turn.getAskedAt()))
                .toList();
        return new ConversationView(conversation.getId(), conversation.getTitle(), conversation.getCreatedAt(),
                conversation.getUpdatedAt(), history);
    }

    private AssistantConversation lockedConversation(ConversationOwner owner, UUID conversationId) {
        return conversations.lockOwned(conversationId, owner.personId(), owner.role()).orElseThrow(ConversationStore::notFound);
    }

    private static String titleOf(String question) {
        return cut(question.strip(), TITLE_MAX_LENGTH);
    }

    static String cut(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
        return text.substring(0, end);
    }

    private static ApiException notFound() {
        return ApiException.notFound("Conversation not found.");
    }
}
