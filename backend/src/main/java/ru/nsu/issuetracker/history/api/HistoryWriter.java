package ru.nsu.issuetracker.history.api;

import java.util.List;
import java.util.UUID;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.model.FieldChange;

public interface HistoryWriter {
    FieldChange change(String field, Object beforeValue, Object afterValue);

    void record(EventType type, UUID projectId, UUID objectId, String objectName, UUID taskId, List<FieldChange> changes);
}
