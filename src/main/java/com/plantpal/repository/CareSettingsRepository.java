package com.plantpal.repository;

import com.plantpal.domain.CareSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CareSettingsRepository extends JpaRepository<CareSettings, Long> {
}
