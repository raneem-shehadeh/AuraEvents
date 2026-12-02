package org.example.event.model;

import java.time.LocalTime;

public record TicketPlan(LocalTime start, LocalTime end, int capacity) {}
