package org.example.event.model;

import org.example.event.util.SchemaValidation;

import java.math.BigDecimal;
import java.time.LocalTime;

public record EventSpeaker(Integer eventKey, int speakerId, LocalTime sessionTime, String topic, BigDecimal agreedFee) {
    public EventSpeaker {
        if (eventKey == null || speakerId < 1 || sessionTime == null) throw new IllegalArgumentException("Select an event, speaker, and session time.");
        topic = SchemaValidation.required(topic, "a speaker topic");
        SchemaValidation.money(agreedFee);
    }

}
