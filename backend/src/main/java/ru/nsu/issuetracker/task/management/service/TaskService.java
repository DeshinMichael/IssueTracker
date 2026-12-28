package ru.nsu.issuetracker.task.management.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryQueries;
import ru.nsu.issuetracker.history.api.HistoryFilter;
import ru.nsu.issuetracker.history.api.HistoryResponse;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.model.FieldChange;
import ru.nsu.issuetracker.project.api.BoardRevision;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.PermissionScopes;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.projectaccess.api.ProjectMembers;
import ru.nsu.issuetracker.project.api.ScopeKind;
import ru.nsu.issuetracker.security.api.CurrentActor;
import ru.nsu.issuetracker.task.management.dto.CreateTaskRequest;
import ru.nsu.issuetracker.task.management.dto.MoveTaskRequest;
import ru.nsu.issuetracker.task.management.dto.TaskDetails;
import ru.nsu.issuetracker.task.management.dto.TaskPatch;
import ru.nsu.issuetracker.task.management.entity.Task;
import ru.nsu.issuetracker.task.management.exception.TaskException;
import ru.nsu.issuetracker.task.management.repository.TaskRepository;
import ru.nsu.issuetracker.task.tag.service.TagService;
import ru.nsu.issuetracker.workflow.api.ColumnTasks;
import ru.nsu.issuetracker.workflow.api.WorkflowQueries;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;
import tools.jackson.databind.JsonNode;

@Service
public class TaskService implements ColumnTasks {
    private final TaskRepository tasks;
    private final ProjectAccess access;
    private final BoardRevision revisions;
    private final PermissionScopes permissions;
    private final WorkflowQueries workflows;
    private final ProjectMembers members;
    private final CurrentActor currentUser;
    private final TaskReadService read;
    private final HistoryWriter history;
    private final HistoryQueries historyQueries;
    private final TagService tags;

    public TaskService(TaskRepository tasks, ProjectAccess access, WorkflowQueries workflows,
            ProjectMembers members, CurrentActor currentUser, TaskReadService read, HistoryWriter history,
            TagService tags, PermissionScopes permissions, HistoryQueries historyQueries, BoardRevision revisions) {
        this.permissions = permissions;
        this.tasks = tasks;
        this.tags = tags;
        this.access = access;
        this.revisions = revisions;
        this.workflows = workflows;
        this.members = members;
        this.currentUser = currentUser;
        this.read = read;
        this.history = history;
        this.historyQueries = historyQueries;
    }

    @Transactional
    public TaskDetails create(UUID projectId, CreateTaskRequest request) {
        access.lockForChange(projectId, ProjectAction.VIEW_BOARD, PermissionScope.project(projectId));
        var column = workflows.initialColumn(projectId);
        access.require(projectId, ProjectAction.CREATE_TASK, PermissionScope.column(projectId, column.id()));
        var input = request.normalized();
        if (!members.areMembers(projectId, input.assigneeIds())) {
            throw new TaskException(422, "ASSIGNEE_NOT_IN_PROJECT");
        }
        if (!input.tags().isEmpty()) {
            access.require(projectId, ProjectAction.ADD_TAG, PermissionScope.column(projectId, column.id()));
            tags.addMissing(projectId, input.tags());
        }
        var task = new Task(UUID.randomUUID(), projectId, column.workflowId(), column.id(), currentUser.id(),
                input.title(), input.description(), input.priority(), input.dueDate(),
                tasks.nextPosition(column.id()), Instant.now().truncatedTo(ChronoUnit.MICROS),
                input.assigneeIds(), input.tags());
        var details = read.details(tasks.saveAndFlush(task));
        revisions.advanceBoardVersion(projectId);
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

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HistoryResponse history(UUID projectId, UUID taskId, HistoryFilter filter) {
        requireTask(projectId, taskId);
        return historyQueries.forTask(projectId, taskId, filter);
    }

    @Transactional(readOnly = true)
    public TaskDetails get(UUID projectId, UUID taskId) {
        return read.details(requireTask(projectId, taskId));
    }

    private Task requireTask(UUID projectId, UUID taskId) {
        access.require(projectId, ProjectAction.VIEW_TASK, PermissionScope.task(projectId, taskId));
        return tasks.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new TaskException(404, "TASK_NOT_FOUND"));
    }

    private Task lockTask(UUID projectId, UUID taskId) {
        access.lockForChange(projectId, ProjectAction.VIEW_TASK, PermissionScope.task(projectId, taskId));
        return tasks.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new TaskException(404, "TASK_NOT_FOUND"));
    }

    @Transactional
    public void delete(UUID projectId, UUID taskId) {
        var task = lockTask(projectId, taskId);
        var scope = new PermissionScope(projectId, ScopeKind.TASK, taskId, task.columnId());
        access.require(projectId, ProjectAction.DELETE_TASK, scope);
        permissions.removeScope(scope);
        tasks.delete(task);
        tasks.flush();
        tasks.deferPositionCheck();
        renumber(tasks.findByProjectIdAndColumnIdOrderByPosition(projectId, task.columnId()));
        revisions.advanceBoardVersion(projectId);
        history.record(EventType.TASK_DELETED, projectId, taskId, task.title(), taskId, List.of());
    }

    @Transactional
    public TaskDetails update(UUID projectId, UUID taskId, JsonNode fields) {
        var task = lockTask(projectId, taskId);
        var patch = new TaskPatch(fields);
        var scope = new PermissionScope(projectId, ScopeKind.TASK, taskId, task.columnId());
        if (patch.editsDetails()) {
            access.require(projectId, ProjectAction.EDIT_TASK, scope);
        }
        if (patch.editsTags()) {
            access.require(projectId, ProjectAction.ADD_TAG, scope);
        }
        patch.checkVersion(task.updatedAt());
        var before = read.details(task);
        var input = patch.normalized(before);
        if (!members.areMembers(projectId, input.assigneeIds())) {
            throw new TaskException(422, "ASSIGNEE_NOT_IN_PROJECT");
        }
        int position = patch.position(task.position());
        if (position == task.position()
                && input.title().equals(before.title()) && Objects.equals(input.description(), before.description())
                && input.priority().equals(before.priority()) && Objects.equals(input.dueDate(), before.dueDate())
                && input.tags().equals(before.tags())
                && input.assigneeIds().equals(before.assignees().stream().map(person -> person.id()).toList())) {
            return before;
        }
        if (patch.editsTags()) {
            tags.addMissing(projectId, input.tags());
        }
        if (position != task.position()) {
            reorder(task, position);
        }
        task.updateDetails(input.title(), input.description(), input.priority(), input.dueDate(),
                input.assigneeIds(), input.tags(), task.nextUpdate());
        tasks.flush();
        var after = read.details(task);
        var changes = new ArrayList<FieldChange>();
        changed(changes, "title", before.title(), after.title());
        changed(changes, "description", before.description(), after.description());
        changed(changes, "priority", before.priority(), after.priority());
        changed(changes, "assignees", before.assignees(), after.assignees());
        changed(changes, "position", before.position(), after.position());
        changed(changes, "tags", before.tags(), after.tags());
        changed(changes, "dueDate", before.dueDate(), after.dueDate());
        revisions.advanceBoardVersion(projectId);
        history.record(EventType.TASK_UPDATED, projectId, taskId, task.title(), taskId, changes);
        return after;
    }

    private void reorder(Task task, int position) {
        var column = tasks.findByProjectIdAndColumnIdOrderByPosition(task.projectId(), task.columnId());
        if (position >= column.size()) {
            throw TaskException.invalidField("position", "INVALID_FORMAT");
        }
        tasks.deferPositionCheck();
        column.remove(task);
        column.add(position, task);
        task.moveTo(task.columnId(), position, task.updatedAt());
        renumber(column);
    }

    private void renumber(List<Task> column) {
        for (int position = 0; position < column.size(); position++) {
            var task = column.get(position);
            if (task.position() != position) {
                var change = history.change("position", task.position(), position);
                task.moveTo(task.columnId(), position, task.nextUpdate());
                history.record(EventType.TASK_UPDATED, task.projectId(), task.id(), task.title(), task.id(), List.of(change));
            }
        }
    }

    private void changed(List<FieldChange> changes, String field, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            changes.add(history.change(field, before, after));
        }
    }

    @Transactional
    public TaskDetails move(UUID projectId, UUID taskId, MoveTaskRequest request) {
        access.lockForChange(projectId, ProjectAction.VIEW_TASK, PermissionScope.task(projectId, taskId));
        var input = request.normalized();
        var task = tasks.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new TaskException(404, "TASK_NOT_FOUND"));
        var source = workflows.column(task.workflowId(), input.expectedColumnId())
                .orElseThrow(() -> new TaskException(404, "COLUMN_NOT_FOUND"));
        var target = workflows.column(task.workflowId(), input.targetColumnId())
                .orElseThrow(() -> new TaskException(404, "COLUMN_NOT_FOUND"));
        if (!task.columnId().equals(input.expectedColumnId())) {
            throw new TaskException(409, "CONFLICT_STATE");
        }
        var transition = workflows.requireTransition(projectId, task.workflowId(), source.id(), target.id());
        access.require(projectId, ProjectAction.MOVE_TASK,
                PermissionScope.transition(projectId, transition.id(), source.id()));
        revisions.advanceBoardVersion(projectId);
        move(projectId, task, source, target, tasks.nextPosition(target.id()));
        tasks.flush();
        tasks.deferPositionCheck();
        renumber(tasks.findByProjectIdAndColumnIdOrderByPosition(projectId, source.id()));
        tasks.flush();
        return read.details(task);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean occupied(UUID projectId, UUID columnId) {
        return tasks.existsByProjectIdAndColumnId(projectId, columnId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void migrate(UUID projectId, WorkflowColumn source, WorkflowColumn target) {
        int position = tasks.nextPosition(target.id());
        for (var task : tasks.findByProjectIdAndColumnIdOrderByPosition(projectId, source.id())) {
            move(projectId, task, source, target, position++);
        }
        tasks.flush();
    }

    private void move(UUID projectId, Task task, WorkflowColumn source, WorkflowColumn target, int position) {
        task.moveTo(target.id(), position, task.nextUpdate());
        history.record(EventType.TASK_MOVED, projectId, task.id(), task.title(), task.id(), List.of(
                history.change("column", Map.of("id", source.id(), "name", source.name()),
                        Map.of("id", target.id(), "name", target.name()))));
    }
}
