package com.bloodbridge.domain.model;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.InventoryStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BloodUnitDomainTest {

    @Test
    void mapsDatabaseCodesToEnumsAndBack() {
        assertEquals(BloodGroup.A_POSITIVE, BloodGroup.fromDbCode("A_POS"));
        assertEquals("O_NEG", BloodGroup.O_NEGATIVE.dbCode());

        assertEquals(BloodComponent.PACKED_RED_CELLS, BloodComponent.fromDbCode("PACKED_RBC"));
        assertEquals("PACKED_RBC", BloodComponent.PACKED_RED_CELLS.dbCode());

        assertEquals(InventoryStatus.ALLOCATED, InventoryStatus.fromDbCode("DISPATCHED"));
        assertEquals(InventoryStatus.UNAVAILABLE, InventoryStatus.fromDbCode("USED"));
        assertThrows(ValidationException.class, () -> BloodGroup.fromDbCode("UNKNOWN"));
    }

    @Test
    void enforcesExpiryBoundaryAndBlocksEditsOnAllocatedUnits() {
        LocalDate collection = LocalDate.of(2026, 12, 1);
        LocalDate expiry = LocalDate.of(2026, 12, 12);

        BloodUnit unit = new BloodUnit(
                "UNIT-DOM-1",
                BloodGroup.O_NEGATIVE,
                BloodComponent.PACKED_RED_CELLS,
                collection,
                expiry,
                1L
        );

        assertFalse(unit.isExpiredAsOf(LocalDate.of(2026, 12, 12)));
        assertTrue(unit.isAvailableAsOf(LocalDate.of(2026, 12, 12)));
        assertTrue(unit.isExpiredAsOf(LocalDate.of(2026, 12, 13)));
        assertFalse(unit.isAvailableAsOf(LocalDate.of(2026, 12, 13)));

        unit.transitionStatus(InventoryStatus.ALLOCATED, null, LocalDate.of(2026, 12, 12));
        assertThrows(BusinessRuleException.class, () -> unit.updatePermittedDetails(
                BloodGroup.O_NEGATIVE,
                BloodComponent.WHOLE_BLOOD,
                collection,
                expiry.plusDays(5),
                LocalDate.of(2026, 12, 12)
        ));
    }
}
