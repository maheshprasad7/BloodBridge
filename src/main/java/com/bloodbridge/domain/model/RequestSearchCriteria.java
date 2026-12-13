package com.bloodbridge.domain.model;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestStatus;

/**
 * Filter criteria for searching blood requests across blood group, component,
 * priority, status, and requesting hospital. Null fields act as wildcards.
 */
public record RequestSearchCriteria(
        Long hospitalId,
        BloodGroup bloodGroup,
        BloodComponent component,
        RequestPriority priority,
        RequestStatus status
) {
    public static RequestSearchCriteria all() {
        return new RequestSearchCriteria(null, null, null, null, null);
    }
}
