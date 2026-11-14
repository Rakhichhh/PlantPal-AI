package com.plantpal.pattern.strategy;

import com.plantpal.domain.CareMode;
import com.plantpal.domain.CareTaskType;
import com.plantpal.domain.Plant;

import java.time.LocalDate;

public interface CareSchedulingStrategy {
    CareMode mode();

    LocalDate nextSoilCheck(Plant plant, LocalDate lastDate);
    LocalDate nextInspection(Plant plant, LocalDate lastDate);
    LocalDate nextFertilizing(Plant plant, LocalDate lastDate);

    default LocalDate nextDueDate(CareTaskType type, Plant plant, LocalDate lastDate) {
        if (type == null) {
            throw new IllegalArgumentException("Care task type required");
        }
        return switch (type) {
            case SOIL_CHECK -> nextSoilCheck(plant, lastDate);
            case INSPECT -> nextInspection(plant, lastDate);
            case FERTILIZE -> nextFertilizing(plant, lastDate);
        };
    }
}