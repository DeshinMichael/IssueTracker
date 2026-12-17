package ru.nsu.issuetracker.workflow.controller;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.web.ApiError;
import ru.nsu.issuetracker.workflow.api.WorkflowBoard;
import ru.nsu.issuetracker.workflow.api.WorkflowException;
import ru.nsu.issuetracker.workflow.dto.WorkflowDetails;
import ru.nsu.issuetracker.workflow.dto.WorkflowInput;
import ru.nsu.issuetracker.workflow.service.WorkflowEditor;
import ru.nsu.issuetracker.workflow.service.WorkflowService;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/projects/{projectId}/workflow")
public class WorkflowController {
    private final WorkflowService workflows;

    private final WorkflowEditor editor;

    public WorkflowController(WorkflowService workflows, WorkflowEditor editor) {
        this.editor = editor;
        this.workflows = workflows;
    }

    @GetMapping
    public WorkflowDetails get(@PathVariable UUID projectId) {
        return workflows.details(projectId);
    }

    @PostMapping("/columns")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkflowBoard.ColumnDetails createColumn(@PathVariable UUID projectId, @RequestBody JsonNode data) {
        return editor.saveColumn(projectId, null, new WorkflowInput(data));
    }

    @PatchMapping("/columns/{columnId}")
    public WorkflowBoard.ColumnDetails updateColumn(@PathVariable UUID projectId,
            @PathVariable UUID columnId, @RequestBody JsonNode data) {
        return editor.saveColumn(projectId, columnId, new WorkflowInput(data));
    }

    @DeleteMapping("/columns/{columnId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteColumn(@PathVariable UUID projectId, @PathVariable UUID columnId,
            @RequestParam(required = false) String targetColumnId) {
        editor.deleteColumn(projectId, columnId, targetColumnId == null ? null : WorkflowInput.uuid(targetColumnId));
    }

    @PatchMapping("/start-column")
    public WorkflowDetails start(@PathVariable UUID projectId, @RequestBody JsonNode data) {
        return editor.start(projectId, new WorkflowInput(data));
    }

    @PostMapping("/transitions")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkflowBoard.TransitionDetails createTransition(@PathVariable UUID projectId, @RequestBody JsonNode data) {
        return editor.saveTransition(projectId, null, new WorkflowInput(data));
    }

    @PatchMapping("/transitions/{transitionId}")
    public WorkflowBoard.TransitionDetails updateTransition(@PathVariable UUID projectId,
            @PathVariable UUID transitionId, @RequestBody JsonNode data) {
        return editor.saveTransition(projectId, transitionId, new WorkflowInput(data));
    }

    @DeleteMapping("/transitions/{transitionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTransition(@PathVariable UUID projectId, @PathVariable UUID transitionId) {
        editor.deleteTransition(projectId, transitionId);
    }

    @PostMapping("/batch")
    public WorkflowDetails batch(@PathVariable UUID projectId, @RequestBody JsonNode data) {
        return editor.batch(projectId, new WorkflowInput(data));
    }

    @ExceptionHandler(WorkflowException.class)
    ResponseEntity<ApiError> error(WorkflowException error) {
        return ResponseEntity.status(error.status()).body(error.error());
    }
}
