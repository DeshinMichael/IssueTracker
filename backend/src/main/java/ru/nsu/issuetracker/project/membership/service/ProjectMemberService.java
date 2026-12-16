package ru.nsu.issuetracker.project.membership.service;

import java.util.Collection;
import java.util.Set;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.membership.dto.MemberDetails;
import ru.nsu.issuetracker.project.membership.repository.ProjectMemberRepository;
import ru.nsu.issuetracker.project.api.ProjectMembers;

@Service
public class ProjectMemberService implements ProjectMembers {
    private final ProjectMemberRepository members;
    private final ProjectAccess access;

    public ProjectMemberService(ProjectMemberRepository members, ProjectAccess access) {
        this.members = members;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<MemberDetails> list(UUID projectId) {
        access.require(projectId, ProjectAction.VIEW_MEMBERS, PermissionScope.project(projectId));
        return members.listMembers(projectId).stream().map(row -> MemberDetails.from(row, row.role())).toList();
    }

    @Override
    public boolean areMembers(UUID projectId, Collection<UUID> userIds) {
        var ids = Set.copyOf(userIds);
        return ids.isEmpty() || members.countByIdProjectIdAndIdUserIdIn(projectId, ids) == ids.size();
    }
}
