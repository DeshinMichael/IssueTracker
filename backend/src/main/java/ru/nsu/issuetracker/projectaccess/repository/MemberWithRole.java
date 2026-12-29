package ru.nsu.issuetracker.projectaccess.repository;

import ru.nsu.issuetracker.projectaccess.entity.ProjectMember;
import ru.nsu.issuetracker.projectaccess.entity.ProjectRole;

public record MemberWithRole(ProjectMember member, String name, String email, ProjectRole role) { }
