package ru.nsu.issuetracker.project.api;

import java.util.UUID;

public interface BoardRevision {
    void advanceBoardVersion(UUID projectId);
}
