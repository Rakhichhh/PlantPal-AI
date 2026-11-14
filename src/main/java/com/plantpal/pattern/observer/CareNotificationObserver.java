package com.plantpal.pattern.observer;

import com.plantpal.domain.CareNotification;
import com.plantpal.domain.CareTaskType;
import com.plantpal.pattern.decorator.*;
import com.plantpal.repository.CareNotificationRepository;
import com.plantpal.repository.PlantRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Existing Observer creates composable Decorator notifications.
 */
@Component
public class CareNotificationObserver implements CareObserver {
    private final CareNotificationRepository notifications;
    private final PlantRepository plants;

    public CareNotificationObserver(CareNotificationRepository notifications, PlantRepository plants) {
        this.notifications = notifications;
        this.plants = plants;
    }

    @Override
    public int priority() {
        return 20;
    }

    @Override
    public void onCareEvent(CareEvent event) {
        String message = switch (event.type()) {
            case PLANT_CREATED -> "Care schedule created";
            case PLANT_UPDATED -> "Care schedule recalculated";
            case CARE_MODE_CHANGED -> "Care strategy changed";
            case SOIL_CHECK_COMPLETED -> "Next soil check scheduled";
            case TASK_COMPLETED -> completionMessage(event.taskType());
        };
        NotificationText decorated = new BasicNotification(message);
        var plant = plants.findById(event.plantId());
        if (plant.isPresent()) {
            decorated = new PlantNameDecorator(decorated, plant.get().getNickname());
        }
        String tip = completionTip(event);
        if (tip != null) {
            decorated = new CareTipDecorator(decorated, tip);
        }
        notifications.save(new CareNotification(event.plantId(), decorated.render(), Instant.now()));
    }

    private String completionMessage(CareTaskType taskType) {
        if (taskType == null) return "Next care task scheduled";
        return switch (taskType) {
            case SOIL_CHECK -> "Next soil check scheduled";
            case INSPECT -> "Next leaf inspection scheduled";
            case FERTILIZE -> "Next fertilizing scheduled";
        };
    }

    private String completionTip(CareEvent event) {
        CareTaskType effectiveType = event.type() == CareEventType.SOIL_CHECK_COMPLETED
                ? CareTaskType.SOIL_CHECK
                : (event.type() == CareEventType.TASK_COMPLETED ? event.taskType() : null);
        if (effectiveType == null) return null;
        return switch (effectiveType) {
            case SOIL_CHECK -> "Check soil moisture before watering";
            case INSPECT -> "Check leaves for pests, yellowing, or dust";
            case FERTILIZE -> "Feed during active growth with diluted fertilizer";
        };
    }
}