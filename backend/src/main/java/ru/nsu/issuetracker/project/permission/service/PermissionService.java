package ru.nsu.issuetracker.project.permission.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ProjectContext;
import ru.nsu.issuetracker.project.api.ScopeKind;
import ru.nsu.issuetracker.project.api.WorkflowPermissions;
import ru.nsu.issuetracker.project.management.exception.ProjectRoleException;
import ru.nsu.issuetracker.project.membership.repository.ProjectMemberRepository;
import ru.nsu.issuetracker.project.permission.dto.PermissionInput;
import ru.nsu.issuetracker.project.permission.entity.PermissionMatrix;
import ru.nsu.issuetracker.project.permission.entity.PermissionRule;
import ru.nsu.issuetracker.project.permission.repository.PermissionRuleRepository;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;
import ru.nsu.issuetracker.project.role.repository.ProjectRoleRepository;
import ru.nsu.issuetracker.security.api.CurrentActor;
import ru.nsu.issuetracker.workflow.api.WorkflowQueries;
import tools.jackson.databind.JsonNode;

@Service
public class PermissionService implements WorkflowPermissions {
    private final ProjectAccess access;
    private final ProjectRoleRepository roles;
    private final PermissionRuleRepository rules;
    private final ProjectMemberRepository members;
    private final WorkflowQueries workflows;
    private final CurrentActor actor;

    public PermissionService(PermissionRuleRepository rules, ProjectMemberRepository members,
            WorkflowQueries workflows, CurrentActor actor, ProjectAccess access, ProjectRoleRepository roles) {
        this.access = access;
        this.roles = roles;
        this.rules = rules;
        this.members = members;
        this.workflows = workflows;
        this.actor = actor;
    }

    public Map<UUID, List<PermissionRule>> readProject(UUID projectId) {
        return rules.findByProject(projectId);
    }

    public List<PermissionRule> read(UUID roleId) {
        return rules.findByRole(roleId);
    }

    public List<PermissionRule> update(ProjectContext context, UUID roleId, List<PermissionRule> before, JsonNode input) {
        var after = PermissionInput.merge(before, input);
        var previous = new HashSet<>(before);
        var next = new HashSet<>(after);
        if (previous.equals(next)) {
            return before;
        }
        var matrix = new PermissionMatrix(read(context.roleId()));
        for (var rule : before) {
            if (!next.contains(rule)) {
                checkChange(context, matrix, rule, false);
            }
        }
        for (var rule : after) {
            if (!previous.contains(rule)) {
                checkChange(context, matrix, rule, true);
            }
        }
        rules.replace(roleId, after);
        return after;
    }

    private void checkChange(ProjectContext context, PermissionMatrix matrix, PermissionRule rule, boolean grant) {
        var project = context.projectId();
        var scope = resolve(project, rule);
        var users = rule.userRestrictions();
        if (!users.isEmpty() && members.countByIdProjectIdAndIdUserIdIn(project, users) != users.size()) {
            throw new ProjectRoleException(404, "MEMBER_NOT_FOUND", "Участник не найден");
        }
        if (context.hasAllPermissions()) {
            return;
        }
        var manager = PermissionInput.MANAGERS.get(rule.action().group());
        var managementScope = manager == ProjectAction.MANAGE_COLUMN_PERMISSIONS ? scope : PermissionScope.project(project);
        if (!matrix.allows(manager, managementScope, actor.id())
                || (grant && !matrix.canGrant(rule, scope, actor.id()))) {
            throw new AccessDeniedException("Cannot change permissions");
        }
    }

    public void requireRemoval(ProjectContext context, List<PermissionRule> grants) {
        var matrix = new PermissionMatrix(read(context.roleId()));
        for (var rule : grants) {
            checkChange(context, matrix, rule, false);
        }
    }

    public void requireAssignment(ProjectContext context, ProjectRole target, boolean demotesAdmin) {
        if (context.hasAllPermissions()) {
            return;
        }
        if (target.hasAllPermissions() || demotesAdmin) {
            throw new AccessDeniedException("Administrator required");
        }
        var matrix = new PermissionMatrix(read(context.roleId()));
        for (var rule : read(target.id())) {
            if (!matrix.canGrant(rule, resolve(context.projectId(), rule), actor.id())) {
                throw new AccessDeniedException("Cannot delegate role");
            }
        }
    }

    private PermissionScope resolve(UUID project, PermissionRule rule) {
        var id = rule.scopeId();
        if (rule.scopeType() == ScopeKind.PROJECT && project.equals(id)) {
            return PermissionScope.project(project);
        }
        if (rule.scopeType() == ScopeKind.TASK) {
            var column = rules.taskColumn(project, id);
            if (column.isPresent()) {
                return new PermissionScope(project, ScopeKind.TASK, id, column.get());
            }
        }
        if (rule.scopeType() == ScopeKind.COLUMN && workflows.containsColumn(project, id)) {
            if (rule.action() == ProjectAction.CREATE_TASK && !workflows.initialColumn(project).id().equals(id)) {
                throw new ProjectRoleException(400, "VALIDATION_ERROR", "Укажите стартовую колонку");
            }
            return PermissionScope.column(project, id);
        }
        if (rule.scopeType() == ScopeKind.TRANSITION) {
            var source = workflows.transitionSource(project, id);
            if (source.isPresent()) {
                return PermissionScope.transition(project, id, source.get());
            }
        }
        throw new ProjectRoleException(404, rule.scopeType() + "_NOT_FOUND", "Объект не найден в проекте");
    }

    @Override
    public List<TransitionRestriction> transitionRestrictions(UUID projectId) {
        return rules.transitionRestrictions(projectId);
    }

    @Override
    public void setAllowedRoles(PermissionScope transition, Set<UUID> selected) {
        var project = transition.projectId();
        var permissions = rules.findByProject(project);
        var changes = new LinkedHashMap<UUID, List<PermissionRule>>();
        var grant = new PermissionRule(ProjectAction.MOVE_TASK, ScopeKind.TRANSITION, transition.resourceId(), List.of());
        boolean grantsAccess = false;
        var unknown = new HashSet<>(selected);
        for (var role : roles.findByProjectIdOrderByName(project)) {
            boolean allowed = unknown.remove(role.id());
            if (role.hasAllPermissions()) {
                continue;
            }
            var before = permissions.getOrDefault(role.id(), List.of());
            if (allowed == new PermissionMatrix(before).includes(ProjectAction.MOVE_TASK, transition)) {
                continue;
            }
            var after = new ArrayList<>(before);
            if (allowed) {
                grantsAccess = true;
                after.add(grant);
            } else {
                after.removeIf(rule -> rule.action() == ProjectAction.MOVE_TASK && rule.scopeType() == ScopeKind.TRANSITION
                        && rule.scopeId().equals(transition.resourceId()));
                if (new PermissionMatrix(after).includes(ProjectAction.MOVE_TASK, transition)) {
                    throw new ProjectRoleException(400, "VALIDATION_ERROR", "Роль имеет право проекта или колонки");
                }
            }
            changes.put(role.id(), after);
        }
        if (!unknown.isEmpty()) {
            throw new ProjectRoleException(404, "ROLE_NOT_FOUND", "Роль не найдена");
        }
        if (changes.isEmpty()) {
            return;
        }
        var context = access.require(project, ProjectAction.MANAGE_COLUMN_PERMISSIONS, transition);
        if (grantsAccess && !context.hasAllPermissions()) {
            var matrix = new PermissionMatrix(permissions.getOrDefault(context.roleId(), List.of()));
            if (!matrix.canGrant(grant, transition, actor.id())) {
                throw new AccessDeniedException("Cannot grant transition");
            }
        }
        changes.forEach(rules::replace);
    }

    public void removeMemberRestrictions(UUID projectId, UUID userId) {
        rules.removeMemberRestrictions(projectId, userId);
    }

    @Override
    public void removeScope(PermissionScope scope) {
        rules.removeScope(scope);
    }

    @Override
    public void removeCreationRules(UUID projectId, UUID previousStart) {
        rules.removeCreationRules(projectId, previousStart);
    }
}
