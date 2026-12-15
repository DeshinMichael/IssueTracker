package ru.nsu.issuetracker.task.management.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.recording.service.HistoryService;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.membership.entity.ProjectMemberId;
import ru.nsu.issuetracker.project.membership.repository.ProjectMemberRepository;
import ru.nsu.issuetracker.security.api.CurrentActor;
import ru.nsu.issuetracker.task.management.dto.CreateTaskRequest;
import ru.nsu.issuetracker.task.management.dto.MoveTaskRequest;
import ru.nsu.issuetracker.task.management.dto.TaskDetails;
import ru.nsu.issuetracker.task.management.entity.Task;
import ru.nsu.issuetracker.task.management.exception.TaskException;
import ru.nsu.issuetracker.task.management.repository.TaskRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowColumnRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowTransitionRepository;

@Service
public class TaskService {
    private final TaskRepository tasks;
    private final ProjectAccess access;
    private final WorkflowRepository workflows;
    private final ProjectMemberRepository members;
    private final CurrentActor currentUser;
    private final TaskReadService read;
    private final WorkflowColumnRepository columns;
    private final WorkflowTransitionRepository transitions;
    private final HistoryService history;

    public TaskService(TaskRepository tasks, ProjectAccess access, WorkflowRepository workflows,
            ProjectMemberRepository members, CurrentActor currentUser, TaskReadService read,
            WorkflowColumnRepository columns, WorkflowTransitionRepository transitions, HistoryService history) {
        this.tasks = tasks;
        this.access = access;
        this.workflows = workflows;
        this.members = members;
        this.currentUser = currentUser;
        this.read = read;
        this.columns = columns;
        this.transitions = transitions;
        this.history = history;
    }

    @Transactional
    public TaskDetails create(UUID projectId, CreateTaskRequest request) {
        access.lockForChange(projectId, ProjectAction.CREATE_TASK, PermissionScope.project(projectId));
        var input = request.normalized();
        var membershipIds = input.assigneeIds().stream().map(user -> new ProjectMemberId(projectId, user)).toList();
        if (!membershipIds.isEmpty() && members.findAllById(membershipIds).size() != membershipIds.size()) {
            throw new TaskException(422, "ASSIGNEE_NOT_IN_PROJECT");
        }
        var workflow = workflows.findByProjectId(projectId).orElseThrow();
        var task = new Task(UUID.randomUUID(), projectId, workflow.id(), workflow.startColumnId(), currentUser.id(),
                input.title(), input.description(), input.priority(), input.dueDate(),
                tasks.nextPosition(workflow.startColumnId()), Instant.now().truncatedTo(ChronoUnit.MICROS),
                input.assigneeIds(), input.tags());
        var details = read.details(tasks.saveAndFlush(task));
        var column = columns.findById(task.columnId()).orElseThrow();
        history.record(EventType.TASK_CREATED, projectId, task.id(), task.title(), task.id(), List.of(
                history.change("title", null, details.title()),
                history.change("description", null, details.description()),
                history.change("priority", null, details.priority()),
                history.change("assignees", null, details.assignees()),
                history.change("tags", null, details.tags()),
                history.change("dueDate", null, details.dueDate()),
                history.change("column", null, Map.of("id", column.id(), "name", column.name()))));
        return details;
    }

    @Transactional(readOnly = true)
    public TaskDetails get(UUID projectId, UUID taskId) {
        access.require(projectId, ProjectAction.VIEW_TASK, PermissionScope.task(projectId, taskId));
        var task = tasks.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new TaskException(404, "TASK_NOT_FOUND"));
        return read.details(task);
    }

    @Transactional
    public TaskDetails move(UUID projectId, UUID taskId, MoveTaskRequest request) {
        access.lockForChange(projectId, ProjectAction.MOVE_TASK, PermissionScope.project(projectId));
        var input = request.normalized();
        var task = tasks.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new TaskException(404, "TASK_NOT_FOUND"));
        var source = columns.findByIdAndWorkflowId(input.expectedColumnId(), task.workflowId())
                .orElseThrow(() -> new TaskException(404, "COLUMN_NOT_FOUND"));
        var target = columns.findByIdAndWorkflowId(input.targetColumnId(), task.workflowId())
                .orElseThrow(() -> new TaskException(404, "COLUMN_NOT_FOUND"));
        if (!task.columnId().equals(input.expectedColumnId())) {
            throw new TaskException(409, "CONFLICT_STATE");
        }
        if (input.expectedColumnId().equals(input.targetColumnId())
                || !transitions.existsByWorkflowIdAndSourceIdAndTargetId(task.workflowId(),
                        input.expectedColumnId(), input.targetColumnId())) {
            throw new TaskException(422, "TRANSITION_NOT_ALLOWED");
        }
        task.moveTo(input.targetColumnId(), tasks.nextPosition(input.targetColumnId()),
                Instant.now().truncatedTo(ChronoUnit.MICROS));
        tasks.flush();
        history.record(EventType.TASK_MOVED, projectId, task.id(), task.title(), task.id(), List.of(
                history.change("column", Map.of("id", source.id(), "name", source.name()),
                        Map.of("id", target.id(), "name", target.name()))));
        return read.details(task);
    }
}
