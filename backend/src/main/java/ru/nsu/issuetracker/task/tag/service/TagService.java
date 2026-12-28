package ru.nsu.issuetracker.task.tag.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.task.tag.entity.Tag;
import ru.nsu.issuetracker.task.tag.repository.TagRepository;
import ru.nsu.issuetracker.taskmanagement.api.TaskTags;

@Service
public class TagService implements TaskTags {
    private final TagRepository tags;
    private final ProjectAccess access;

    public TagService(TagRepository tags, ProjectAccess access) {
        this.tags = tags;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<Tag> options(UUID projectId) {
        access.require(projectId, ProjectAction.VIEW_BOARD, PermissionScope.project(projectId));
        return tags.findByProjectIdOrderByNameAsc(projectId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void findOrCreate(UUID projectId, List<String> names) {
        if (!names.isEmpty()) {
            tags.addMissing(projectId, names);
        }
    }
}
