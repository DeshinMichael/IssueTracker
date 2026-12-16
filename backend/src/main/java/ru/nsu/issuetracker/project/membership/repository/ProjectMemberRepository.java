package ru.nsu.issuetracker.project.membership.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.issuetracker.project.membership.entity.ProjectMember;
import ru.nsu.issuetracker.project.membership.entity.ProjectMemberId;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, ProjectMemberId> {
    String MEMBER_QUERY = """
            select new ru.nsu.issuetracker.project.membership.repository.MemberWithRole(m, u.displayName, u.email, r)
            from ProjectMember m join User u on u.id = m.id.userId
            join ProjectRole r on r.id = m.roleId and r.projectId = m.id.projectId
            where m.id.projectId = :projectId
            """;

    @Query(MEMBER_QUERY + " and m.id.userId in :userIds")
    List<MemberWithRole> findMembers(UUID projectId, Collection<UUID> userIds);

    @Query("""
            select count(m) from ProjectMember m join ProjectRole r on r.id = m.roleId
            where m.id.projectId = :projectId and r.hasAllPermissions = true
            """)
    long countAdmins(UUID projectId);

    @Query(MEMBER_QUERY + " order by m.joinedAt, m.id.userId")
    List<MemberWithRole> listMembers(UUID projectId);

    long countByIdProjectIdAndIdUserIdIn(UUID projectId, Collection<UUID> userIds);
}
