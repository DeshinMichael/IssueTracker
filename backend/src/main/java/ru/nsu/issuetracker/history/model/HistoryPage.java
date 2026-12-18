package ru.nsu.issuetracker.history.model;

import java.util.List;

public record HistoryPage(List<ActivityEvent> items, long total) { }
