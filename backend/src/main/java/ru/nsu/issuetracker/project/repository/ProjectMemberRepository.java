package ru.nsu.issuetracker.project.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.issuetracker.project.entity.ProjectMember;
import ru.nsu.issuetracker.project.entity.ProjectMemberId;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, ProjectMemberId> {
}
