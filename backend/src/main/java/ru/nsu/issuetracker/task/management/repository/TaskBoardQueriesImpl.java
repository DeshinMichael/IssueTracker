package ru.nsu.issuetracker.task.management.repository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Nulls;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import ru.nsu.issuetracker.task.management.dto.TaskFilter;
import ru.nsu.issuetracker.task.management.entity.Task;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;

class TaskBoardQueriesImpl implements TaskBoardQueries {
    private final EntityManager manager;

    TaskBoardQueriesImpl(EntityManager manager) {
        this.manager = manager;
    }

    @Override
    public List<Task> findForBoard(UUID projectId, TaskFilter filter) {
        var cb = manager.getCriteriaBuilder();
        var query = cb.createQuery(Task.class);
        var task = query.from(Task.class);
        var column = query.from(WorkflowColumn.class);
        var conditions = new ArrayList<Predicate>();
        conditions.add(cb.equal(task.get("projectId"), projectId));
        conditions.add(cb.equal(column.get("id"), task.get("columnId")));
        if (filter.search() != null) {
            var search = cb.lower(cb.parameter(String.class, "search"));
            conditions.add(cb.or(
                    cb.gt(cb.locate(cb.lower(task.get("title")), search), 0),
                    cb.gt(cb.locate(cb.lower(task.get("description")), search), 0)));
        }
        if (!filter.priorities().isEmpty()) {
            conditions.add(task.get("priority").in(filter.priorities()));
        }
        if (filter.unassigned() || !filter.assigneeIds().isEmpty()) {
            conditions.add(assignees(cb, query, task, filter));
        }
        if (!filter.tags().isEmpty()) {
            conditions.add(tags(cb, query, task, filter));
        }
        addDeadlines(cb, task.get("dueDate"), filter, conditions);
        query.select(task).where(conditions);
        query.orderBy(cb.asc(column.get("position")), taskOrder(cb, task, filter),
                cb.asc(task.get("createdAt")), cb.asc(task.get("id")));
        var result = manager.createQuery(query);
        if (filter.search() != null) {
            result.setParameter("search", filter.search());
        }
        return result.getResultList();
    }

    private Order taskOrder(CriteriaBuilder cb, Root<Task> task, TaskFilter filter) {
        Expression<?> field = switch (filter.sortBy()) {
            case POSITION -> task.get("position");
            case PRIORITY -> cb.<String, Integer>selectCase(task.get("priority"))
                    .when("LOW", 0).when("NORMAL", 1).when("HIGH", 2).when("CRITICAL", 3).otherwise(4);
            case DUE_DATE -> task.get("dueDate");
            case CREATED_AT -> task.get("createdAt");
            case UPDATED_AT -> task.get("updatedAt");
            case TITLE -> task.get("title");
        };
        return filter.sortOrder() == TaskFilter.SortOrder.ASC
                ? cb.asc(field, Nulls.LAST) : cb.desc(field, Nulls.LAST);
    }

    private Predicate assignees(CriteriaBuilder cb, CriteriaQuery<Task> query, Root<Task> task, TaskFilter filter) {
        if (filter.assigneeIds().isEmpty()) {
            return cb.isEmpty(task.get("assignees"));
        }
        var assigned = query.subquery(Integer.class);
        var person = assigned.correlate(task).join("assignees");
        assigned.select(cb.literal(1)).where(person.get("userId").in(filter.assigneeIds()));
        var matches = cb.exists(assigned);
        return filter.unassigned() ? cb.or(matches, cb.isEmpty(task.get("assignees"))) : matches;
    }

    private Predicate tags(CriteriaBuilder cb, CriteriaQuery<Task> query, Root<Task> task, TaskFilter filter) {
        var matching = query.subquery(Long.class);
        var tag = matching.correlate(task).join("tags");
        matching.where(tag.in(filter.tags()));
        if (filter.tagMode() == TaskFilter.TagMode.ALL) {
            return cb.equal(matching.select(cb.countDistinct(tag)), (long) filter.tags().size());
        }
        return cb.exists(matching.select(cb.literal(1L)));
    }

    private void addDeadlines(CriteriaBuilder cb, Path<Instant> due, TaskFilter filter, List<Predicate> conditions) {
        if (filter.dueAfter() != null) {
            var start = filter.dueAfter().truncatedTo(ChronoUnit.MICROS);
            conditions.add(start.equals(filter.dueAfter()) ? cb.greaterThanOrEqualTo(due, start)
                    : cb.greaterThan(due, start));
        }
        if (filter.dueBefore() != null) {
            conditions.add(cb.lessThanOrEqualTo(due, filter.dueBefore().truncatedTo(ChronoUnit.MICROS)));
        }
        if (filter.overdue()) {
            var now = Instant.now();
            var limit = now.truncatedTo(ChronoUnit.MICROS);
            conditions.add(limit.equals(now) ? cb.lessThan(due, limit) : cb.lessThanOrEqualTo(due, limit));
        }
    }
}
