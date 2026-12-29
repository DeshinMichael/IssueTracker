package ru.nsu.issuetracker.project.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.BoardRevision;
import ru.nsu.issuetracker.project.api.ProjectContext;
import ru.nsu.issuetracker.project.entity.Project;

public interface ProjectRepository extends JpaRepository<Project, UUID>, BoardRevision {
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    @Modifying
    @Query("update Project p set p.boardVersion = p.boardVersion + 1 where p.id = :projectId")
    void advanceBoardVersion(@Param("projectId") UUID projectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select p from Project p where p.id = :projectId and exists
            (select m from ProjectMember m where m.id.projectId = p.id and m.id.userId = :userId)
            """)
    java.util.Optional<Project> lockAccessibleProject(@Param("projectId") UUID projectId, @Param("userId") UUID userId);

    @Query("""
            select new ru.nsu.issuetracker.project.api.ProjectContext(
                p.id, p.name, p.description, p.createdAt, m.id.userId, r.id, r.name, r.hasAllPermissions, p.boardVersion)
            from Project p join ProjectMember m on m.id.projectId = p.id
            join ProjectRole r on r.id = m.roleId and r.projectId = p.id
            where m.id.userId = :userId
            order by p.createdAt desc, p.id desc
            """)
    List<ProjectContext> findAccessibleProjects(@Param("userId") UUID userId);

    @Query("""
            select new ru.nsu.issuetracker.project.api.ProjectContext(
                p.id, p.name, p.description, p.createdAt, m.id.userId, r.id, r.name, r.hasAllPermissions, p.boardVersion)
            from Project p join ProjectMember m on m.id.projectId = p.id
            join ProjectRole r on r.id = m.roleId and r.projectId = p.id
            where m.id.userId = :userId and p.id = :projectId
            """)
    java.util.Optional<ProjectContext> findAccessibleProject(
            @Param("projectId") UUID projectId, @Param("userId") UUID userId);
}
