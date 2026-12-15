package ru.nsu.issuetracker.project.membership.service;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ru.nsu.issuetracker.project.api.ProjectMembers;
import ru.nsu.issuetracker.project.membership.repository.ProjectMemberRepository;

@Service
public class ProjectMemberService implements ProjectMembers {
    private final ProjectMemberRepository members;

    public ProjectMemberService(ProjectMemberRepository members) {
        this.members = members;
    }

    @Override
    public boolean areMembers(UUID projectId, Collection<UUID> userIds) {
        var ids = Set.copyOf(userIds);
        return ids.isEmpty() || members.countByIdProjectIdAndIdUserIdIn(projectId, ids) == ids.size();
    }
}
