package ru.nsu.issuetracker.workflow.service;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ru.nsu.issuetracker.workflow.api.WorkflowException;
import ru.nsu.issuetracker.workflow.entity.TransitionKind;
import ru.nsu.issuetracker.workflow.entity.WorkflowTransition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static ru.nsu.issuetracker.workflow.entity.TransitionKind.FORWARD;
import static ru.nsu.issuetracker.workflow.entity.TransitionKind.RETURN;

class WorkflowGraphRulesTest {
    private final UUID workflow = UUID.randomUUID();
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();

    @Test
    void traversesCyclesOnceAndIgnoresReturns() {
        var graph = new WorkflowGraphRules(List.of(edge(a, b, FORWARD), edge(b, c, FORWARD),
                edge(c, a, FORWARD), edge(c, d, FORWARD), edge(d, b, RETURN)));
        assertThat(graph.previousColumns(b)).containsExactlyInAnyOrder(a, c);
        assertThat(graph.previousColumns(UUID.randomUUID())).isEmpty();
        graph.validate();
    }

    @Test
    void validatesEveryTargetAgainstRemainingPaths() {
        var ab = edge(a, b, FORWARD);
        var ac = edge(a, c, FORWARD);
        var bd = edge(b, d, FORWARD);
        var cd = edge(c, d, FORWARD);
        var da = edge(d, a, RETURN);
        var db = edge(d, b, RETURN);
        new WorkflowGraphRules(List.of(ab, ac, bd, cd, da, db)).validate();
        new WorkflowGraphRules(List.of(ab, ac, cd, da)).validate();
        assertThatThrownBy(() -> new WorkflowGraphRules(List.of(ab, ac, cd, da, db)).validate())
                .isInstanceOf(WorkflowException.class);
        assertThatThrownBy(() -> new WorkflowGraphRules(List.of(ab, ac, da)).validate())
                .isInstanceOf(WorkflowException.class);
    }

    private WorkflowTransition edge(UUID from, UUID to, TransitionKind kind) {
        return new WorkflowTransition(UUID.randomUUID(), workflow, from, to, kind);
    }
}
