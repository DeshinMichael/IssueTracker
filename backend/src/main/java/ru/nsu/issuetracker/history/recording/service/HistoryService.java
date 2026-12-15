package ru.nsu.issuetracker.history.recording.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.ActivityEvent;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.model.FieldChange;
import ru.nsu.issuetracker.history.recording.repository.HistoryRepository;
import ru.nsu.issuetracker.security.api.CurrentActor;
import ru.nsu.issuetracker.user.repository.UserRepository;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class HistoryService implements HistoryWriter {
    private final HistoryRepository events;
    private final CurrentActor currentUser;
    private final UserRepository users;
    private final JsonMapper json;

    public HistoryService(HistoryRepository events, CurrentActor currentUser, UserRepository users, JsonMapper json) {
        this.events = events;
        this.currentUser = currentUser;
        this.users = users;
        this.json = json;
    }

    @Override
    public FieldChange change(String field, Object beforeValue, Object afterValue) {
        return new FieldChange(field, json.valueToTree(beforeValue), json.valueToTree(afterValue));
    }

    @Override
    public void record(EventType type, UUID projectId, UUID objectId, String objectName, UUID taskId,
            List<FieldChange> changes) {
        var actorId = currentUser.id();
        var actor = users.findById(actorId).orElseThrow();
        events.append(new ActivityEvent(UUID.randomUUID(), projectId, actorId, actor.displayName(), type,
                objectId, objectName, taskId, Instant.now().truncatedTo(ChronoUnit.MICROS), changes));
    }
}
