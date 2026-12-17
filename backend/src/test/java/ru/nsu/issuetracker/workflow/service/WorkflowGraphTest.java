package ru.nsu.issuetracker.workflow.service;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ru.nsu.issuetracker.workflow.entity.TransitionKind;
import ru.nsu.issuetracker.workflow.entity.WorkflowTransition;

import static org.assertj.core.api.Assertions.assertThat;
import static ru.nsu.issuetracker.workflow.entity.TransitionKind.FORWARD;
import static ru.nsu.issuetracker.workflow.entity.TransitionKind.RETURN;

class WorkflowGraphTest {
    private final UUID workflow = UUID.randomUUID();
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();

    @Test
    void traversesCyclesOnceAndIgnoresReturns() {
        var graph = new WorkflowGraph(List.of(edge(a, b, FORWARD), edge(b, c, FORWARD),
                edge(c, a, FORWARD), edge(c, d, FORWARD), edge(d, b, RETURN)));
        assertThat(graph.predecessors(b)).containsExactlyInAnyOrder(a, c);
        assertThat(graph.predecessors(UUID.randomUUID())).isEmpty();
        assertThat(graph.validReturns()).isTrue();
    }

    @Test
    void validatesEveryTargetAgainstRemainingPaths() {
        var ab = edge(a, b, FORWARD);
        var ac = edge(a, c, FORWARD);
        var bd = edge(b, d, FORWARD);
        var cd = edge(c, d, FORWARD);
        var da = edge(d, a, RETURN);
        var db = edge(d, b, RETURN);
        assertThat(new WorkflowGraph(List.of(ab, ac, bd, cd, da, db)).validReturns()).isTrue();
        assertThat(new WorkflowGraph(List.of(ab, ac, cd, da)).validReturns()).isTrue();
        assertThat(new WorkflowGraph(List.of(ab, ac, cd, da, db)).validReturns()).isFalse();
        assertThat(new WorkflowGraph(List.of(ab, ac, da)).validReturns()).isFalse();
    }

    private WorkflowTransition edge(UUID from, UUID to, TransitionKind kind) {
        return new WorkflowTransition(UUID.randomUUID(), workflow, from, to, kind);
    }
}
