
package com.plantpal.pattern.facade;

import com.plantpal.api.PlantRequest;
import com.plantpal.domain.*;
import com.plantpal.pattern.visitor.*;
import com.plantpal.repository.*;
import com.plantpal.service.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Service
public class PlantCareFacade {

    private final PlantService plantService;
    private final CarePlanningService planningService;
    private final PlantRepository plants;
    private final CareTaskRepository tasks;
    private final CareNotificationRepository notifications;
    private final Clock clock;

    @Autowired
    public PlantCareFacade(
            PlantService plantService,
            CarePlanningService planningService,
            PlantRepository plants,
            CareTaskRepository tasks,
            CareNotificationRepository notifications
    ) {
        this(
                plantService,
                planningService,
                plants,
                tasks,
                notifications,
                Clock.systemDefaultZone()
        );
    }

    // Constructor for isolated tests
    public PlantCareFacade(
            PlantService plantService,
            CarePlanningService planningService,
            PlantRepository plants,
            CareTaskRepository tasks,
            CareNotificationRepository notifications,
            Clock clock
    ) {
        this.plantService = plantService;
        this.planningService = planningService;
        this.plants = plants;
        this.tasks = tasks;
        this.notifications = notifications;
        this.clock = clock;
    }

    // Register a plant using Builder and Factory Method
    @Transactional
    public Plant registerPlant(PlantRequest request) {
        return plantService.add(request);
    }

    // Switch care strategy
    @Transactional
    public CareSettings chooseCareMode(Long plantId, CareMode mode) {
        return planningService.changeMode(plantId, mode);
    }

    // Mark a care task as completed
    @Transactional
    public CareTask completeCareTask(Long taskId) {
        return plantService.completeTask(taskId, true);
    }

    // Collect care statistics using Visitor
    @Transactional(readOnly = true)
    public CareSummary careSummary() {

        CareStatisticsVisitor visitor =
                new CareStatisticsVisitor(LocalDate.now(clock));

        plants.findAll()
                .stream()
                .map(PlantReportEntry::new)
                .forEach(entry -> entry.accept(visitor));

        tasks.findAll()
                .stream()
                .map(TaskReportEntry::new)
                .forEach(entry -> entry.accept(visitor));

        notifications.findAll()
                .stream()
                .map(NotificationReportEntry::new)
                .forEach(entry -> entry.accept(visitor));

        return visitor.summary();
    }

    // Return all care tasks
    @Transactional(readOnly = true)
    public List<CareTask> careTasks() {
        return tasks.findAllByOrderByDueDateAsc();
    }
}
