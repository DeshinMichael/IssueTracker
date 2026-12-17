package ru.nsu.issuetracker.workflow.entity;

public enum TransitionKind {
    FORWARD, RETURN;

    public String apiName() {
        return this == RETURN ? "BACKWARD" : "FORWARD";
    }
}
