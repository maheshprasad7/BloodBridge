package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.domain.model.InventorySearchCriteria;
import com.bloodbridge.domain.model.InventorySummary;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for individual {@link BloodUnit} inventory records.
 */
public interface BloodUnitRepository {

    BloodUnit save(BloodUnit bloodUnit);

    Optional<BloodUnit> findById(long id);

    Optional<BloodUnit> findByUnitId(String unitId);

    List<BloodUnit> findByHospital(long hospitalId);

    List<BloodUnit> findByBloodGroup(BloodGroup bloodGroup);

    List<BloodUnit> findByComponent(BloodComponent component);

    List<BloodUnit> findByStatus(InventoryStatus status);

    List<BloodUnit> search(InventorySearchCriteria criteria);

    List<BloodUnit> findAvailableInventory(LocalDate asOfDate);

    BloodUnit update(BloodUnit bloodUnit);

    void updateStatus(String unitId, InventoryStatus status, String quarantineReason);

    InventorySummary getInventorySummary(LocalDate asOfDate);
}
