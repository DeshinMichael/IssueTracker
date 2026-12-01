package ru.nsu.issuetracker.task.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.entity.ProjectMemberId;
import ru.nsu.issuetracker.project.repository.ProjectMemberRepository;
import ru.nsu.issuetracker.project.service.ProjectAccessService;
import ru.nsu.issuetracker.security.CurrentUser;
import ru.nsu.issuetracker.task.dto.CreateTaskRequest;
import ru.nsu.issuetracker.task.dto.TaskDetails;
import ru.nsu.issuetracker.task.entity.Task;
import ru.nsu.issuetracker.task.exception.TaskException;
import ru.nsu.issuetracker.task.repository.TaskRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowRepository;

@Service
public class TaskService {
    private final TaskRepository tasks;
    private final ProjectAccessService access;
    private final WorkflowRepository workflows;
    private final ProjectMemberRepository members;
    private final CurrentUser currentUser;
    private final TaskReadService read;

    public TaskService(TaskRepository tasks, ProjectAccessService access, WorkflowRepository workflows,
            ProjectMemberRepository members, CurrentUser currentUser, TaskReadService read) {
        this.tasks = tasks;
        this.access = access;
        this.workflows = workflows;
        this.members = members;
        this.currentUser = currentUser;
        this.read = read;
    }

    @Transactional
    public TaskDetails create(UUID projectId, CreateTaskRequest request) {
        access.lockForChange(projectId);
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
        return read.details(tasks.saveAndFlush(task));
    }

    @Transactional(readOnly = true)
    public TaskDetails get(UUID projectId, UUID taskId) {
        access.requireFullAccess(projectId);
        var task = tasks.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new TaskException(404, "TASK_NOT_FOUND"));
        return read.details(task);
    }
}
