package com.plantpal.pattern.strategy;

import com.plantpal.domain.CareMode;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class CareStrategyRegistry {

    private final Map<CareMode, CareSchedulingStrategy> strategyMap;

    public CareStrategyRegistry(List<CareSchedulingStrategy> strategies) {
        this.strategyMap = strategies.stream()
                .collect(Collectors.toMap(
                        CareSchedulingStrategy::mode, // Updated method reference
                        Function.identity()
                ));
    }

    public CareSchedulingStrategy forMode(CareMode mode) {
        CareSchedulingStrategy strategy = strategyMap.get(mode);
        if (strategy == null) {
            return strategyMap.get(CareMode.STANDARD);
        }
        return strategy;
    }
}