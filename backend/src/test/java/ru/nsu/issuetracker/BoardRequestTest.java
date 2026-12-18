package ru.nsu.issuetracker;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.util.LinkedMultiValueMap;
import ru.nsu.issuetracker.task.board.dto.BoardRequest;
import ru.nsu.issuetracker.task.management.dto.TaskFilter;
import ru.nsu.issuetracker.task.management.exception.TaskException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BoardRequestTest {
    @Test
    void defaultsMatchAnExplicitReset() {
        var query = new LinkedMultiValueMap<String, String>();
        var defaults = BoardRequest.parse(query);
        query.add("sortBy", "position");
        query.add("sortOrder", "ASC");
        query.add("overdue", "false");
        query.add("tagMode", "ANY");
        assertThat(BoardRequest.parse(query)).isEqualTo(defaults);
    }

    @Test
    void normalizesValuesWithoutSplittingTags() {
        var id = UUID.randomUUID();
        var query = new LinkedMultiValueMap<String, String>();
        query.add("search", "  task  ");
        query.add("priority", "HIGH,LOW,HIGH");
        query.add("assigneeId", id + ",unassigned," + id);
        query.add("tag", " UI,UX ");
        query.add("tag", "UI,UX");
        query.add("tag", "😀".repeat(30));
        query.add("tagMode", "ALL");
        query.add("dueAfter", "2026-12-01T10:00:00.123456789Z");
        query.add("dueBefore", "2026-12-01T10:00:00.123456789Z");
        var filter = BoardRequest.parse(query);
        assertThat(filter.search()).isEqualTo("task");
        assertThat(filter.priorities()).containsExactlyInAnyOrder("LOW", "HIGH");
        assertThat(filter.assigneeIds()).containsExactly(id);
        assertThat(filter.unassigned()).isTrue();
        assertThat(filter.tags()).containsExactlyInAnyOrder("UI,UX", "😀".repeat(30));
        assertThat(filter.tagMode()).isEqualTo(TaskFilter.TagMode.ALL);
        assertThat(filter.dueAfter()).isEqualTo(Instant.parse("2026-12-01T10:00:00.123456789Z"));
        assertThat(filter.dueBefore()).isEqualTo(filter.dueAfter());
    }

    @ParameterizedTest
    @ValueSource(strings = {"search= ", "tag=", "tagMode=NONE", "priority=HIGH,", "priority=UNKNOWN",
            "assigneeId=1-2-3-4-5", "assigneeId=unassigned,invalid", "dueAfter=yesterday",
            "dueBefore=2026-12-01T11:00:00+01:00", "overdue=1", "sortBy=id", "sortOrder=desc", "unknown=1",
            "sortBy=title&sortBy=position", "dueAfter=2026-12-02T00:00:00Z&dueBefore=2026-12-01T00:00:00Z"})
    void rejectsInvalidParameters(String input) {
        var query = new LinkedMultiValueMap<String, String>();
        for (var pair : input.split("&")) {
            var parts = pair.split("=", 2);
            query.add(parts[0], parts[1]);
        }
        assertInvalid(query);
    }

    @Test
    void checksTextLengthInCodePoints() {
        var query = new LinkedMultiValueMap<String, String>();
        query.add("search", "😀".repeat(100));
        assertThat(BoardRequest.parse(query).search()).isEqualTo("😀".repeat(100));
        query.set("search", "a".repeat(101));
        assertInvalid(query);
        query.clear();
        query.add("tag", "😀".repeat(31));
        assertInvalid(query);
    }

    private void assertInvalid(LinkedMultiValueMap<String, String> query) {
        var error = assertThrows(TaskException.class, () -> BoardRequest.parse(query));
        assertThat(error.status()).isEqualTo(400);
        assertThat(error.error().code()).isEqualTo("INVALID_REQUEST");
    }
}
