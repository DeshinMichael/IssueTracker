package ru.nsu.issuetracker.workflow.dto;

import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

import static ru.nsu.issuetracker.workflow.api.WorkflowException.badRequest;
import static ru.nsu.issuetracker.workflow.api.WorkflowException.invalid;

public record WorkflowInput(JsonNode data) {
    public void fields(String... allowed) {
        if (!data.isObject() || !Set.of(allowed).containsAll(data.propertyNames())) {
            throw badRequest();
        }
        if (data.isEmpty()) {
            throw invalid(allowed[0], "REQUIRED");
        }
    }

    public String text(String field) {
        var value = data.path(field);
        if (value.isMissingNode() || value.isNull()) {
            throw invalid(field, "REQUIRED");
        }
        if (!value.isString()) {
            throw badRequest();
        }
        return value.asString();
    }

    public UUID id(String field) {
        return uuid(text(field));
    }

    public static UUID uuid(String value) {
        try {
            var id = UUID.fromString(value);
            if (!id.toString().equalsIgnoreCase(value)) {
                throw badRequest();
            }
            return id;
        } catch (IllegalArgumentException ex) {
            throw badRequest();
        }
    }

    public String name() {
        var name = text("name").strip();
        if (name.isEmpty()) {
            throw invalid("name", "REQUIRED");
        }
        if (name.codePointCount(0, name.length()) > 60) {
            throw invalid("name", "TOO_LONG");
        }
        return name;
    }

    public int position(int fallback, int maximum) {
        if (!data.has("position")) {
            return fallback;
        }
        var value = data.get("position");
        if (!value.isIntegralNumber()) {
            throw badRequest();
        }
        if (!value.canConvertToInt() || value.asInt() < 0 || value.asInt() > maximum) {
            throw invalid("position", "INVALID_FORMAT");
        }
        return value.asInt();
    }
}
