package ru.nsu.issuetracker.workflow.controller;

import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.workflow.dto.WorkflowDetails;
import ru.nsu.issuetracker.workflow.service.WorkflowService;

@RestController
@RequestMapping("/api/projects/{projectId}/workflow")
public class WorkflowController {
    private final WorkflowService workflows;

    public WorkflowController(WorkflowService workflows) {
        this.workflows = workflows;
    }

    @GetMapping
    public WorkflowDetails get(@PathVariable UUID projectId) {
        return workflows.details(projectId);
    }
}
