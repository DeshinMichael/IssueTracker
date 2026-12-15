package ru.nsu.issuetracker.project.membership.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.issuetracker.project.membership.entity.ProjectMember;
import ru.nsu.issuetracker.project.membership.entity.ProjectMemberId;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, ProjectMemberId> {
}
