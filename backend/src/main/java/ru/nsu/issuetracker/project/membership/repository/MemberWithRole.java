package ru.nsu.issuetracker.project.membership.repository;

import ru.nsu.issuetracker.project.membership.entity.ProjectMember;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;

public record MemberWithRole(ProjectMember member, String name, String email, ProjectRole role) { }
