package ru.nsu.issuetracker.history.entity;

import tools.jackson.databind.JsonNode;

public record FieldChange(String field, JsonNode beforeValue, JsonNode afterValue) {
    public FieldChange {
        beforeValue = beforeValue == null ? null : beforeValue.deepCopy();
        afterValue = afterValue == null ? null : afterValue.deepCopy();
    }
}
