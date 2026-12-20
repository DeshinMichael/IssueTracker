package ru.nsu.issuetracker.task.board.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ETag;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ProjectContext;
import ru.nsu.issuetracker.project.management.dto.ProjectSummary;
import ru.nsu.issuetracker.security.api.CurrentActor;
import ru.nsu.issuetracker.task.board.dto.ProjectBoard;
import ru.nsu.issuetracker.task.management.dto.TaskCard;
import ru.nsu.issuetracker.task.management.dto.TaskFilter;
import ru.nsu.issuetracker.task.management.service.TaskReadService;
import ru.nsu.issuetracker.workflow.api.WorkflowQueries;
import tools.jackson.databind.json.JsonMapper;

@Service
public class TaskBoardService {
    private final ProjectAccess access;
    private final WorkflowQueries workflows;
    private final TaskReadService tasks;
    private final CurrentActor actor;
    private final JsonMapper json;

    public TaskBoardService(ProjectAccess access, WorkflowQueries workflows, TaskReadService tasks,
            CurrentActor actor, JsonMapper json) {
        this.actor = actor;
        this.json = json;
        this.access = access;
        this.workflows = workflows;
        this.tasks = tasks;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BoardResult board(UUID projectId, TaskFilter filter, List<String> ifNoneMatch) {
        var context = access.require(projectId, ProjectAction.VIEW_BOARD, PermissionScope.project(projectId));
        var overdue = filter.overdue() ? tasks.cards(projectId, filter) : List.<TaskCard>of();
        var tag = boardTag(context, filter, overdue);
        boolean unchanged = ifNoneMatch.stream().flatMap(value -> ETag.parse(value).stream())
                .anyMatch(candidate -> candidate.isWildcard() || candidate.compare(tag, false));
        if (unchanged) {
            return new BoardResult(context.boardVersion(), tag.formattedTag(), null);
        }
        var cards = filter.overdue() ? overdue : tasks.cards(projectId, filter);
        var board = new ProjectBoard(ProjectSummary.from(context), workflows.board(projectId), cards);
        return new BoardResult(context.boardVersion(), tag.formattedTag(), board);
    }

    private ETag boardTag(ProjectContext context, TaskFilter filter, List<TaskCard> overdue) {
        var ids = overdue.stream().map(TaskCard::id).toList();
        var key = json.writeValueAsBytes(List.of(context, actor.id(), filter, ids));
        try {
            var hash = MessageDigest.getInstance("SHA-256").digest(key);
            return new ETag(HexFormat.of().formatHex(hash), true);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record BoardResult(long version, String etag, ProjectBoard board) { }
}
