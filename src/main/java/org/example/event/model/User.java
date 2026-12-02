package org.example.event.model;

import java.util.UUID;

public record User(String id, String fullName, Role role, UUID employeeKey) {}
