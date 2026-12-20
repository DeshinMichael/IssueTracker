package ru.nsu.issuetracker.project.management.repository;

import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.BoardRevision;
import ru.nsu.issuetracker.project.management.entity.Project;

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
            select new ru.nsu.issuetracker.project.management.repository.ProjectWithRole(p, r)
            from Project p join ProjectMember m on m.id.projectId = p.id
            join ProjectRole r on r.id = m.roleId and r.projectId = p.id
            where m.id.userId = :userId
            order by p.createdAt desc, p.id desc
            """)
    List<ProjectWithRole> findAccessibleProjects(@Param("userId") UUID userId);

    @Query("""
            select new ru.nsu.issuetracker.project.management.repository.ProjectWithRole(p, r)
            from Project p join ProjectMember m on m.id.projectId = p.id
            join ProjectRole r on r.id = m.roleId and r.projectId = p.id
            where m.id.userId = :userId and p.id = :projectId
            """)
    java.util.Optional<ProjectWithRole> findAccessibleProject(
            @Param("projectId") UUID projectId, @Param("userId") UUID userId);
}
