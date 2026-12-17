package ru.nsu.issuetracker.workflow.dto;

import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import ru.nsu.issuetracker.workflow.api.WorkflowBoard;

public record WorkflowDetails(UUID projectId, @JsonUnwrapped WorkflowBoard workflow) { }
