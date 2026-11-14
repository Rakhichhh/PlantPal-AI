package com.plantpal.pattern.strategy;

import com.plantpal.domain.CareMode;
import com.plantpal.domain.Plant;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class StandardCareStrategy implements CareSchedulingStrategy {

    @Override
    public CareMode mode() {
        return CareMode.STANDARD;
    }

    @Override
    public LocalDate nextSoilCheck(Plant plant, LocalDate lastDate) {
        int days = plant != null && plant.getWateringIntervalDays() > 0
                ? plant.getWateringIntervalDays()
                : 7;
        return baseDate(lastDate).plusDays(days);
    }

    @Override
    public LocalDate nextInspection(Plant plant, LocalDate lastDate) {
        return baseDate(lastDate).plusDays(14);
    }

    @Override
    public LocalDate nextFertilizing(Plant plant, LocalDate lastDate) {
        return baseDate(lastDate).plusDays(14);
    }

    private LocalDate baseDate(LocalDate lastDate) {
        return lastDate != null ? lastDate : LocalDate.now();
    }
}