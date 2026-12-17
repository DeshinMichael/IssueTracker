package ru.nsu.issuetracker;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ScopeKind;
import ru.nsu.issuetracker.project.permission.entity.PermissionMatrix;
import ru.nsu.issuetracker.project.permission.entity.PermissionRule;

import static org.assertj.core.api.Assertions.assertThat;

class PermissionMatrixTest {
    private final UUID project = UUID.randomUUID();
    private final UUID column = UUID.randomUUID();
    private final UUID task = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();

    @Test
    void combinesApplicableGrantsWithoutSharingRestrictionsBetweenActions() {
        var scope = new PermissionScope(project, ScopeKind.TASK, task, column);
        var other = UUID.randomUUID();
        var matrix = new PermissionMatrix(List.of(
                new PermissionRule(ProjectAction.EDIT_TASK, ScopeKind.PROJECT, project, List.of(other)),
                new PermissionRule(ProjectAction.EDIT_TASK, ScopeKind.COLUMN, column, List.of(actor)),
                new PermissionRule(ProjectAction.COMMENT_TASK, ScopeKind.TASK, task, List.of())));
        assertThat(matrix.allows(ProjectAction.EDIT_TASK, scope, actor)).isTrue();
        assertThat(matrix.allows(ProjectAction.EDIT_TASK, scope, other)).isTrue();
        assertThat(matrix.allows(ProjectAction.EDIT_TASK, scope, UUID.randomUUID())).isFalse();
        assertThat(matrix.allows(ProjectAction.COMMENT_TASK, scope, actor)).isTrue();
        assertThat(matrix.allows(ProjectAction.COMMENT_TASK, PermissionScope.task(project, other), actor)).isFalse();
        assertThat(matrix.allows(ProjectAction.DELETE_TASK, scope, actor)).isFalse();
    }

    @Test
    void columnAccessFollowsTheTaskLocationButCannotGrantPermanentTaskAccess() {
        var current = new PermissionScope(project, ScopeKind.TASK, task, column);
        var moved = new PermissionScope(project, ScopeKind.TASK, task, UUID.randomUUID());
        var action = ProjectAction.EDIT_TASK;
        var grant = new PermissionRule(action, ScopeKind.TASK, task, List.of());
        var local = new PermissionMatrix(List.of(new PermissionRule(action, ScopeKind.COLUMN, column, List.of())));
        assertThat(local.allows(action, current, actor)).isTrue();
        assertThat(local.allows(action, moved, actor)).isFalse();
        assertThat(local.canGrant(grant, current, actor)).isFalse();
        var global = new PermissionMatrix(List.of(new PermissionRule(action, ScopeKind.PROJECT, project, List.of())));
        assertThat(global.canGrant(grant, current, actor)).isTrue();
        assertThat(new PermissionMatrix(List.of(grant)).canGrant(grant, moved, actor)).isTrue();
    }

    @Test
    void separatesHistoryFromMemberActivityAndHonorsProjectScope() {
        var matrix = new PermissionMatrix(List.of(
                new PermissionRule(ProjectAction.VIEW_PROJECT_HISTORY, ScopeKind.PROJECT, project, List.of())));
        assertThat(matrix.allows(ProjectAction.VIEW_PROJECT_HISTORY, PermissionScope.project(project), actor)).isTrue();
        assertThat(matrix.allows(ProjectAction.VIEW_MEMBER_ACTIVITY, PermissionScope.project(project), actor)).isFalse();
        assertThat(matrix.allows(ProjectAction.VIEW_PROJECT_HISTORY,
                PermissionScope.project(UUID.randomUUID()), actor)).isFalse();
    }
}
