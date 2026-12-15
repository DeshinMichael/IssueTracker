package ru.nsu.issuetracker.project.management.repository;

import ru.nsu.issuetracker.project.management.entity.Project;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;

public record ProjectWithRole(Project project, ProjectRole role) { }
