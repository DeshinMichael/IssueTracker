package ru.nsu.issuetracker.workflow.service;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ru.nsu.issuetracker.workflow.entity.TransitionKind;
import ru.nsu.issuetracker.workflow.entity.WorkflowTransition;

final class WorkflowGraph {
    private final Map<UUID, Set<UUID>> incoming = new HashMap<>();
    private final Map<UUID, Set<UUID>> returns = new HashMap<>();

    WorkflowGraph(List<WorkflowTransition> edges) {
        for (var edge : edges) {
            if (edge.kind() == TransitionKind.FORWARD) {
                incoming.computeIfAbsent(edge.targetId(), key -> new LinkedHashSet<>()).add(edge.sourceId());
            } else {
                returns.computeIfAbsent(edge.sourceId(), key -> new LinkedHashSet<>()).add(edge.targetId());
            }
        }
    }

    Set<UUID> predecessors(UUID source) {
        var visited = new LinkedHashSet<UUID>();
        var queue = new ArrayDeque<UUID>();
        visited.add(source);
        queue.add(source);
        while (!queue.isEmpty()) {
            for (var previous : incoming.getOrDefault(queue.remove(), Set.of())) {
                if (visited.add(previous)) {
                    queue.add(previous);
                }
            }
        }
        visited.remove(source);
        return visited;
    }

    boolean validReturns() {
        return returns.entrySet().stream()
                .allMatch(entry -> predecessors(entry.getKey()).containsAll(entry.getValue()));
    }
}
