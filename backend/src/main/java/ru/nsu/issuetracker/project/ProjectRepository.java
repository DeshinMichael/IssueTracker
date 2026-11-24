package ru.nsu.issuetracker.project;

import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRepository extends JpaRepository<Project, UUID> {
    @Query("""
            select new ru.nsu.issuetracker.project.ProjectAccess(p, r)
            from Project p join ProjectMember m on m.id.projectId = p.id
            join ProjectRole r on r.id = m.roleId and r.projectId = p.id
            where m.id.userId = :userId
            order by p.createdAt desc, p.id desc
            """)
    List<ProjectAccess> findAccessibleProjects(@Param("userId") UUID userId);

    @Query("""
            select new ru.nsu.issuetracker.project.ProjectAccess(p, r)
            from Project p join ProjectMember m on m.id.projectId = p.id
            join ProjectRole r on r.id = m.roleId and r.projectId = p.id
            where m.id.userId = :userId and p.id = :projectId
            """)
    java.util.Optional<ProjectAccess> findAccessibleProject(
            @Param("projectId") UUID projectId, @Param("userId") UUID userId);
}
