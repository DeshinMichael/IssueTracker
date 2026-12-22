package ru.nsu.issuetracker.project.management.dto;

import java.util.List;
import ru.nsu.issuetracker.project.api.ProjectContext;
import ru.nsu.issuetracker.project.management.exception.ProjectValidationException;

public class UpdateProjectRequest {
    private String name;
    private String description;
    private boolean nameProvided;
    private boolean descriptionProvided;

    public void setName(String name) {
        this.name = name;
        nameProvided = true;
    }

    public void setDescription(String description) {
        this.description = description;
        descriptionProvided = true;
    }

    public CreateProjectRequest normalized(ProjectContext current) {
        if (!nameProvided && !descriptionProvided) {
            throw new ProjectValidationException(List.of());
        }
        return new CreateProjectRequest(nameProvided ? name : current.projectName(),
                descriptionProvided ? description : current.description()).normalized();
    }
}
