package com.plantpal.pattern.strategy;

import com.plantpal.domain.CareMode;
import com.plantpal.domain.Plant;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class ConservativeCareStrategy implements CareSchedulingStrategy {

    @Override
    public CareMode mode() {
        return CareMode.CONSERVATIVE;
    }

    @Override
    public LocalDate nextSoilCheck(Plant plant, LocalDate lastDate) {
        int days = plant != null && plant.getWateringIntervalDays() > 0
                ? Math.max(1, plant.getWateringIntervalDays() / 2)
                : 3;
        return baseDate(lastDate).plusDays(days);
    }

    @Override
    public LocalDate nextInspection(Plant plant, LocalDate lastDate) {
        return baseDate(lastDate).plusDays(21);
    }

    @Override
    public LocalDate nextFertilizing(Plant plant, LocalDate lastDate) {
        return baseDate(lastDate).plusDays(30);
    }

    private LocalDate baseDate(LocalDate lastDate) {
        return lastDate != null ? lastDate : LocalDate.now();
    }
}