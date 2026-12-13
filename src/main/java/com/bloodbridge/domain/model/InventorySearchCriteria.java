package com.bloodbridge.domain.model;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.InventoryStatus;

/**
 * Filter criteria for searching blood inventory across one or more attributes.
 * Null fields are treated as wildcards (no filter on that attribute).
 */
public record InventorySearchCriteria(
        BloodGroup bloodGroup,
        BloodComponent component,
        Long hospitalId,
        InventoryStatus status
) {
    public static InventorySearchCriteria all() {
        return new InventorySearchCriteria(null, null, null, null);
    }
}
