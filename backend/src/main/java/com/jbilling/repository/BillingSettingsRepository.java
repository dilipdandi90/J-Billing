package com.jbilling.repository;

import com.jbilling.entity.BillingSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BillingSettingsRepository extends JpaRepository<BillingSettings, Long> {
    Optional<BillingSettings> findByUserId(Long userId);
}
