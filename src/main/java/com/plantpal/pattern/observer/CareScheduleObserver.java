package com.plantpal.pattern.observer;

import com.plantpal.domain.*;
import com.plantpal.pattern.factory.CareTaskCreator;
import com.plantpal.pattern.strategy.CareSchedulingStrategy;
import com.plantpal.pattern.strategy.CareStrategyRegistry;
import com.plantpal.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class CareScheduleObserver implements CareObserver {
    private final PlantRepository plants;
    private final CareTaskRepository tasks;
    private final CareSettingsRepository settings;
    private final CareStrategyRegistry registry;
    private final Map<CareTaskType, CareTaskCreator> creators = new EnumMap<>(CareTaskType.class);

    public CareScheduleObserver(
            PlantRepository plants,
            CareTaskRepository tasks,
            CareSettingsRepository settings,
            CareStrategyRegistry registry
    ) {
        this(plants, tasks, settings, registry, List.of());
    }

    @Autowired
    public CareScheduleObserver(
            PlantRepository plants,
            CareTaskRepository tasks,
            CareSettingsRepository settings,
            CareStrategyRegistry registry,
            List<CareTaskCreator> availableCreators
    ) {
        this.plants = plants;
        this.tasks = tasks;
        this.settings = settings;
        this.registry = registry;
        for (CareTaskCreator creator : availableCreators) {
            creators.putIfAbsent(creator.supportedType(), creator);
        }
    }

    @Override
    public int priority() {
        return 10;
    }

    @Override
    public void onCareEvent(CareEvent event) {
        Plant plant = plants.findById(event.plantId()).orElseThrow();
        CareSettings config = settings.findById(event.plantId())
                .orElseGet(() -> settings.save(new CareSettings(event.plantId(), CareMode.STANDARD)));
        CareSchedulingStrategy strategy = registry.forMode(config.getMode());
        LocalDate today = LocalDate.now();
        List<CareTask> plantTasks = tasks.findByPlantIdOrderByDueDateAsc(event.plantId());

        if (event.type() == CareEventType.TASK_COMPLETED || event.type() == CareEventType.SOIL_CHECK_COMPLETED) {
            CareTaskType completedType = event.taskType() != null ? event.taskType() : CareTaskType.SOIL_CHECK;
            LocalDate baseDate = (event.referenceDate() != null && event.referenceDate().isAfter(today))
                    ? event.referenceDate()
                    : today;
            rescheduleTaskType(plant, plantTasks, completedType, strategy, baseDate, true);
            return;
        }

        // Recalculate all pending task types (SOIL_CHECK, INSPECT, FERTILIZE) when strategy or plant changes.
        for (CareTaskType type : CareTaskType.values()) {
            rescheduleTaskType(plant, plantTasks, type, strategy, today, false);
        }
    }

    private void rescheduleTaskType(
            Plant plant,
            List<CareTask> plantTasks,
            CareTaskType type,
            CareSchedulingStrategy strategy,
            LocalDate baseDate,
            boolean createIfMissing
    ) {
        LocalDate nextDate = strategy.nextDueDate(type, plant, baseDate);
        List<CareTask> pending = plantTasks.stream()
                .filter(t -> t.getType() == type && !t.isCompleted())
                .toList();

        if (pending.isEmpty()) {
            if (createIfMissing) {
                tasks.save(buildTask(plant, type, baseDate, nextDate));
            }
            return;
        }

        for (CareTask task : pending) {
            task.setDueDate(nextDate);
            tasks.save(task);
        }
    }

    private CareTask buildTask(Plant plant, CareTaskType type, LocalDate baseDate, LocalDate nextDate) {
        CareTaskCreator creator = creators.get(type);
        if (creator != null) {
            CareTask created = creator.schedule(plant, baseDate);
            created.setDueDate(nextDate);
            return created;
        }
        String defaultTitle = switch (type) {
            case SOIL_CHECK -> "Check soil before watering";
            case INSPECT -> "Inspect leaves and growth";
            case FERTILIZE -> "Review fertilizer needs";
        };
        return new CareTask(plant, type, defaultTitle, nextDate);
    }
}