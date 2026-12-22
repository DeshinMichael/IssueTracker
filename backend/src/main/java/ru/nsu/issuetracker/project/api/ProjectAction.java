package ru.nsu.issuetracker.project.api;

public enum ProjectAction {
    VIEW_BOARD, VIEW_TASK, VIEW_ROLES, VIEW_MEMBERS, UPDATE_PROJECT, DELETE_PROJECT,
    CREATE_ROLE("projectAndMembers"), INVITE_MEMBER("projectAndMembers"), REMOVE_MEMBER("projectAndMembers"),
    CONFIGURE_WORKFLOW("projectAndMembers"), MANAGE_PROJECT_PERMISSIONS("projectAndMembers"),
    MANAGE_COLUMN_PERMISSIONS("projectAndMembers"), MANAGE_COMMENT_PERMISSIONS("projectAndMembers"),
    MANAGE_TASK_PERMISSIONS("projectAndMembers"),
    MOVE_TASK("workflow"), COMMENT_TASK("commentsAndHistory"),
    CREATE_TASK("tasks"), EDIT_TASK("tasks"), DELETE_TASK("tasks"), ADD_TAG("tasks"),
    VIEW_PROJECT_HISTORY("projectAccess"), VIEW_MEMBER_ACTIVITY("projectAccess");

    private final String group;

    ProjectAction() {
        this(null);
    }

    ProjectAction(String group) {
        this.group = group;
    }

    public String group() {
        return group;
    }

    public boolean supports(ScopeKind kind) {
        return switch (this) {
            case VIEW_TASK -> kind == ScopeKind.TASK;
            case MOVE_TASK, MANAGE_COLUMN_PERMISSIONS -> kind != ScopeKind.TASK;
            case CREATE_TASK -> kind == ScopeKind.PROJECT || kind == ScopeKind.COLUMN;
            case EDIT_TASK, DELETE_TASK, ADD_TAG, COMMENT_TASK -> kind != ScopeKind.TRANSITION;
            default -> kind == ScopeKind.PROJECT;
        };
    }
}
