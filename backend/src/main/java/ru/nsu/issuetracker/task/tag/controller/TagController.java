package ru.nsu.issuetracker.task.tag.controller;

import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.task.tag.entity.Tag;
import ru.nsu.issuetracker.task.tag.service.TagService;
import ru.nsu.issuetracker.taskmanagement.dto.TaskRequestIds;

@RestController
public class TagController {
    private final TagService tags;

    public TagController(TagService tags) {
        this.tags = tags;
    }

    @GetMapping("/api/projects/{projectId}/tags")
    public Map<String, List<Tag>> tags(@PathVariable String projectId) {
        return Map.of("items", tags.options(TaskRequestIds.parse(projectId)));
    }
}
