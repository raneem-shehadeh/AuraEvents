package org.example.event.model;

import java.math.BigDecimal;

public record EventCosts(BigDecimal clientPaid, BigDecimal venue, BigDecimal speaker, BigDecimal dj, BigDecimal food) {}
