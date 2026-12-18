package ru.nsu.issuetracker.history.api;

import java.util.UUID;

public interface HistoryQueries {
    HistoryResponse forProject(UUID projectId, UUID actorId, HistoryFilter filter);

    HistoryResponse forTask(UUID projectId, UUID taskId, HistoryFilter filter);

    HistoryResponse forMember(UUID projectId, UUID userId, HistoryFilter filter);
}
