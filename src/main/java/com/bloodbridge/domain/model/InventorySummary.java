package com.bloodbridge.domain.model;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.InventoryStatus;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Derived inventory summary calculated from individual {@link BloodUnit} records.
 * Never relies on manually maintained aggregate counters.
 */
public final class InventorySummary {

    private final long totalUnits;
    private final long availableUnits;
    private final long expiredUnits;
    private final Map<BloodGroup, Long> unitsByBloodGroup;
    private final Map<BloodComponent, Long> unitsByComponent;
    private final Map<Long, Long> unitsByHospitalId;
    private final Map<InventoryStatus, Long> unitsByStatus;

    public InventorySummary(
            long totalUnits,
            long availableUnits,
            long expiredUnits,
            Map<BloodGroup, Long> unitsByBloodGroup,
            Map<BloodComponent, Long> unitsByComponent,
            Map<Long, Long> unitsByHospitalId,
            Map<InventoryStatus, Long> unitsByStatus
    ) {
        this.totalUnits = totalUnits;
        this.availableUnits = availableUnits;
        this.expiredUnits = expiredUnits;
        this.unitsByBloodGroup = unitsByBloodGroup.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new EnumMap<>(unitsByBloodGroup));
        this.unitsByComponent = unitsByComponent.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new EnumMap<>(unitsByComponent));
        this.unitsByHospitalId = Collections.unmodifiableMap(new HashMap<>(unitsByHospitalId));
        this.unitsByStatus = unitsByStatus.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new EnumMap<>(unitsByStatus));
    }

    /**
     * Computes an {@link InventorySummary} from individual blood units as of {@code referenceDate}.
     * Units past their expiry date are counted as expired and excluded from available units even if
     * their persisted status has not yet been swept to {@link InventoryStatus#EXPIRED}.
     */
    public static InventorySummary fromUnits(List<BloodUnit> units, LocalDate referenceDate) {
        Objects.requireNonNull(units, "Units list must not be null");
        Objects.requireNonNull(referenceDate, "Reference date must not be null");

        long total = units.size();
        long available = 0;
        long expired = 0;
        Map<BloodGroup, Long> byGroup = new EnumMap<>(BloodGroup.class);
        Map<BloodComponent, Long> byComponent = new EnumMap<>(BloodComponent.class);
        Map<Long, Long> byHospital = new HashMap<>();
        Map<InventoryStatus, Long> byStatus = new EnumMap<>(InventoryStatus.class);

        for (BloodUnit unit : units) {
            boolean unitExpired = unit.getStatus() == InventoryStatus.EXPIRED || unit.isExpiredAsOf(referenceDate);
            if (unitExpired) {
                expired++;
            } else if (unit.getStatus() == InventoryStatus.AVAILABLE) {
                available++;
            }

            byGroup.merge(unit.getBloodGroup(), 1L, Long::sum);
            byComponent.merge(unit.getComponent(), 1L, Long::sum);
            byHospital.merge(unit.getHospitalId(), 1L, Long::sum);

            InventoryStatus effectiveStatus = unitExpired && unit.getStatus() == InventoryStatus.AVAILABLE
                    ? InventoryStatus.EXPIRED
                    : unit.getStatus();
            byStatus.merge(effectiveStatus, 1L, Long::sum);
        }

        return new InventorySummary(total, available, expired, byGroup, byComponent, byHospital, byStatus);
    }

    public long totalUnits() {
        return totalUnits;
    }

    public long availableUnits() {
        return availableUnits;
    }

    public long expiredUnits() {
        return expiredUnits;
    }

    public Map<BloodGroup, Long> unitsByBloodGroup() {
        return unitsByBloodGroup;
    }

    public Map<BloodComponent, Long> unitsByComponent() {
        return unitsByComponent;
    }

    public Map<Long, Long> unitsByHospitalId() {
        return unitsByHospitalId;
    }

    public Map<InventoryStatus, Long> unitsByStatus() {
        return unitsByStatus;
    }
}
