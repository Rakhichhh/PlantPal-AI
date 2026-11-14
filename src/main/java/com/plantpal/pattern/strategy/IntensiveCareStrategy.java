package com.plantpal.pattern.strategy;

import com.plantpal.domain.CareMode;
import com.plantpal.domain.Plant;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class IntensiveCareStrategy implements CareSchedulingStrategy {

    @Override
    public CareMode mode() {
        return CareMode.INTENSIVE;
    }

    @Override
    public LocalDate nextSoilCheck(Plant plant, LocalDate lastDate) {
        return baseDate(lastDate).plusDays(1);
    }

    @Override
    public LocalDate nextInspection(Plant plant, LocalDate lastDate) {
        return baseDate(lastDate).plusDays(7);
    }

    @Override
    public LocalDate nextFertilizing(Plant plant, LocalDate lastDate) {
        return baseDate(lastDate).plusDays(7);
    }

    private LocalDate baseDate(LocalDate lastDate) {
        return lastDate != null ? lastDate : LocalDate.now();
    }
}