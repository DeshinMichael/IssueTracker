package ru.nsu.issuetracker.taskmanagement.api;

import java.util.List;
import java.util.UUID;

public interface TaskTags {
    void findOrCreate(UUID projectId, List<String> names);
}
