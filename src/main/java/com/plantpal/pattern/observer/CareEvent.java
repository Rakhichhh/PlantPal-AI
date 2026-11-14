package com.plantpal.pattern.observer;

import com.plantpal.domain.CareTaskType;

import java.time.LocalDate;

public record CareEvent(
        CareEventType type,
        Long plantId,
        CareTaskType taskType,
        LocalDate referenceDate
) {
    public CareEvent {
        if (type == null || plantId == null) {
            throw new IllegalArgumentException("Event type and plant ID required");
        }
    }

    public CareEvent(CareEventType type, Long plantId) {
        this(type, plantId, null, null);
    }
}