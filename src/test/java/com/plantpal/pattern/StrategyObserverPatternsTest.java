package com.plantpal.pattern;

import com.plantpal.domain.*;
import com.plantpal.pattern.builder.PlantBuilder;
import com.plantpal.pattern.factory.*;
import com.plantpal.pattern.observer.*;
import com.plantpal.pattern.strategy.*;
import com.plantpal.repository.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class StrategyObserverPatternsTest {
    private final Plant plant = new PlantBuilder().nickname("Monstera").species("Monstera deliciosa")
            .room("Living Room").wateringIntervalDays(7).build();

    @Test
    void standardUsesConfiguredInterval() {
        assertEquals(LocalDate.of(2026, 11, 16), new StandardCareStrategy().nextSoilCheck(plant, LocalDate.of(2026, 11, 9)));
    }

    @Test
    void conservativeChecksSoilEarlier() {
        var date = LocalDate.of(2026, 11, 9);
        assertTrue(new ConservativeCareStrategy().nextSoilCheck(plant, date).isBefore(new StandardCareStrategy().nextSoilCheck(plant, date)));
    }

    @Test
    void strategiesNeverScheduleInPastOrSameDay() {
        Plant small = new PlantBuilder().nickname("A").species("B").room("C").wateringIntervalDays(1).build();
        assertEquals(LocalDate.of(2026, 11, 10), new ConservativeCareStrategy().nextSoilCheck(small, LocalDate.of(2026, 11, 9)));
    }

    @Test
    void registrySelectsCorrectAlgorithm() {
        var registry = new CareStrategyRegistry(List.of(new StandardCareStrategy(), new ConservativeCareStrategy()));
        assertEquals(CareMode.CONSERVATIVE, registry.forMode(CareMode.CONSERVATIVE).mode());
    }

    @Test
    void modeChangeRecalculatesSoilCheckInspectionAndFertilizerDates() {
        ReflectionTestUtils.setField(plant, "id", 1L);

        PlantRepository plants = mock(PlantRepository.class);
        CareTaskRepository tasks = mock(CareTaskRepository.class);
        CareSettingsRepository settings = mock(CareSettingsRepository.class);

        when(plants.findById(1L)).thenReturn(Optional.of(plant));
        when(settings.findById(1L)).thenReturn(Optional.of(new CareSettings(1L, CareMode.INTENSIVE)));
        when(tasks.save(any(CareTask.class))).thenAnswer(inv -> inv.getArgument(0));

        LocalDate today = LocalDate.now();
        CareTask soilTask = new CareTask(plant, CareTaskType.SOIL_CHECK, "Check soil before watering", today.plusDays(7));
        CareTask inspectTask = new CareTask(plant, CareTaskType.INSPECT, "Inspect leaves and growth", today.plusDays(14));
        CareTask fertilizeTask = new CareTask(plant, CareTaskType.FERTILIZE, "Review fertilizer needs", today.plusDays(30));
        CareTask completedHistory = new CareTask(plant, CareTaskType.FERTILIZE, "Old fertilizing", today.minusDays(5));
        completedHistory.setCompleted(true);

        when(tasks.findByPlantIdOrderByDueDateAsc(1L))
                .thenReturn(List.of(soilTask, inspectTask, fertilizeTask, completedHistory));

        var registry = new CareStrategyRegistry(List.of(
                new StandardCareStrategy(),
                new ConservativeCareStrategy(),
                new IntensiveCareStrategy()
        ));
        var observer = new CareScheduleObserver(plants, tasks, settings, registry, List.of(
                new SoilCheckCreator(), new InspectionCreator(), new FertilizeCreator()
        ));

        observer.onCareEvent(new CareEvent(CareEventType.CARE_MODE_CHANGED, 1L));

        assertEquals(today.plusDays(1), soilTask.getDueDate());
        assertEquals(today.plusDays(7), inspectTask.getDueDate());
        assertEquals(today.plusDays(7), fertilizeTask.getDueDate());
        assertEquals(today.minusDays(5), completedHistory.getDueDate());
    }

    @Test
    void completingAnyTaskSchedulesNextOccurrenceWithAdvancedDate() {
        ReflectionTestUtils.setField(plant, "id", 1L);

        PlantRepository plants = mock(PlantRepository.class);
        CareTaskRepository tasks = mock(CareTaskRepository.class);
        CareSettingsRepository settings = mock(CareSettingsRepository.class);

        when(plants.findById(1L)).thenReturn(Optional.of(plant));
        when(settings.findById(1L)).thenReturn(Optional.of(new CareSettings(1L, CareMode.STANDARD)));
        when(tasks.findByPlantIdOrderByDueDateAsc(1L)).thenReturn(List.of());
        when(tasks.save(any(CareTask.class))).thenAnswer(inv -> inv.getArgument(0));

        var registry = new CareStrategyRegistry(List.of(new StandardCareStrategy()));
        var observer = new CareScheduleObserver(plants, tasks, settings, registry, List.of(
                new SoilCheckCreator(), new InspectionCreator(), new FertilizeCreator()
        ));

        LocalDate previousSoilDue = LocalDate.now().plusDays(7);
        LocalDate previousInspectDue = LocalDate.now().plusDays(14);
        LocalDate previousFertilizeDue = LocalDate.now().plusDays(14);

        observer.onCareEvent(new CareEvent(CareEventType.TASK_COMPLETED, 1L, CareTaskType.SOIL_CHECK, previousSoilDue));
        observer.onCareEvent(new CareEvent(CareEventType.TASK_COMPLETED, 1L, CareTaskType.INSPECT, previousInspectDue));
        observer.onCareEvent(new CareEvent(CareEventType.TASK_COMPLETED, 1L, CareTaskType.FERTILIZE, previousFertilizeDue));

        ArgumentCaptor<CareTask> captor = ArgumentCaptor.forClass(CareTask.class);
        verify(tasks, times(3)).save(captor.capture());

        List<CareTask> scheduled = captor.getAllValues();
        assertEquals(previousSoilDue.plusDays(7), scheduled.get(0).getDueDate());
        assertEquals("Check soil before watering", scheduled.get(0).getTitle());

        assertEquals(previousInspectDue.plusDays(14), scheduled.get(1).getDueDate());
        assertEquals("Inspect leaves and growth", scheduled.get(1).getTitle());

        assertEquals(previousFertilizeDue.plusDays(14), scheduled.get(2).getDueDate());
        assertEquals("Review fertilizer needs", scheduled.get(2).getTitle());
    }

    @Test
    void publisherNotifiesBothSubscribersInPriorityOrder() {
        var calls = new ArrayList<String>();
        CareObserver later = new CareObserver() {
            public int priority() {
                return 20;
            }

            public void onCareEvent(CareEvent e) {
                calls.add("notification");
            }
        };
        CareObserver earlier = new CareObserver() {
            public int priority() {
                return 10;
            }

            public void onCareEvent(CareEvent e) {
                calls.add("schedule");
            }
        };
        new CareEventPublisher(List.of(later, earlier)).publish(new CareEvent(CareEventType.PLANT_UPDATED, 1L));
        assertEquals(List.of("schedule", "notification"), calls);
    }

    @Test
    void eventRejectsNullPlant() {
        assertThrows(IllegalArgumentException.class, () -> new CareEvent(CareEventType.PLANT_UPDATED, null));
    }
}