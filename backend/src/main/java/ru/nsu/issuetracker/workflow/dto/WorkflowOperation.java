package ru.nsu.issuetracker.workflow.dto;

import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import static ru.nsu.issuetracker.workflow.api.WorkflowException.badRequest;
import static ru.nsu.issuetracker.workflow.api.WorkflowException.invalid;

public record WorkflowOperation(String type, String ref, WorkflowInput input) {
    public static WorkflowOperation parse(JsonNode node, Map<String, UUID> references) {
        var entry = new WorkflowInput(node);
        entry.fields("type", "ref", "data");
        var type = entry.text("type");
        String ref = null;
        if (node.has("ref")) {
            ref = entry.text("ref");
            if (!type.equals("CREATE_COLUMN") || ref.isBlank()) {
                throw invalid("ref", "INVALID_FORMAT");
            }
            if (references.containsKey(ref)) {
                throw invalid("ref", "DUPLICATE");
            }
        }
        if (!(node.get("data") instanceof ObjectNode data)) {
            throw invalid("data", "REQUIRED");
        }
        var resolved = data.deepCopy();
        switch (type) {
            case "UPDATE_COLUMN" -> resolve(resolved, "columnRef", "columnId", references);
            case "DELETE_COLUMN" -> {
                resolve(resolved, "columnRef", "columnId", references);
                resolve(resolved, "targetRef", "targetColumnId", references);
            }
            case "SET_START_COLUMN" -> resolve(resolved, "startColumnRef", "startColumnId", references);
            case "CREATE_TRANSITION" -> {
                resolve(resolved, "sourceRef", "sourceId", references);
                resolve(resolved, "targetRef", "targetId", references);
            }
            case "CONFIGURE_RETURN" -> {
                for (var field : new String[]{"mode", "targetId", "targetRef"}) {
                    if (data.has(field)) {
                        throw invalid(field, "UNSUPPORTED_VALUE");
                    }
                }
                resolve(resolved, "sourceRef", "sourceId", references);
            }
        }
        return new WorkflowOperation(type, ref, new WorkflowInput(resolved));
    }

    private static void resolve(ObjectNode data, String ref, String id, Map<String, UUID> references) {
        if (!data.has(ref)) {
            return;
        }
        var key = new WorkflowInput(data).text(ref);
        if (data.has(id) || !references.containsKey(key)) {
            throw invalid(ref, "INVALID_FORMAT");
        }
        data.remove(ref);
        data.put(id, references.get(key).toString());
    }

    public WorkflowInput without(String field) {
        if (!(input.data() instanceof ObjectNode data)) {
            throw badRequest();
        }
        var result = data.deepCopy();
        result.remove(field);
        return new WorkflowInput(result);
    }
}
