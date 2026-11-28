package ru.nsu.issuetracker.project.repository;

import ru.nsu.issuetracker.project.entity.Project;
import ru.nsu.issuetracker.project.entity.ProjectRole;

public record ProjectAccess(Project project, ProjectRole role) { }
