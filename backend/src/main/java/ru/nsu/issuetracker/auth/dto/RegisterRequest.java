package ru.nsu.issuetracker.auth.dto;

public record RegisterRequest(String email, String name, String password) { }
