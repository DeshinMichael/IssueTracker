package ru.nsu.issuetracker.project.repository;

import ru.nsu.issuetracker.project.entity.Project;
import ru.nsu.issuetracker.projectaccess.entity.ProjectRole;

public record ProjectWithRole(Project project, ProjectRole role) { }
