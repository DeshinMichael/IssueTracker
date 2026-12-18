package ru.nsu.issuetracker.history.query;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ru.nsu.issuetracker.history.api.HistoryFilter;
import ru.nsu.issuetracker.history.api.HistoryQueries;
import ru.nsu.issuetracker.history.api.HistoryResponse;
import ru.nsu.issuetracker.history.recording.repository.HistoryRepository;

@Service
public class HistoryQueryService implements HistoryQueries {
    private final HistoryRepository events;

    public HistoryQueryService(HistoryRepository events) {
        this.events = events;
    }

    @Override
    public HistoryResponse forProject(UUID projectId, UUID actorId, HistoryFilter filter) {
        return HistoryResponse.from(events.find(projectId, null, actorId, filter));
    }

    @Override
    public HistoryResponse forTask(UUID projectId, UUID taskId, HistoryFilter filter) {
        return HistoryResponse.from(events.find(projectId, taskId, null, filter));
    }

    @Override
    public HistoryResponse forMember(UUID projectId, UUID userId, HistoryFilter filter) {
        return HistoryResponse.from(events.find(projectId, null, userId, filter));
    }
}
