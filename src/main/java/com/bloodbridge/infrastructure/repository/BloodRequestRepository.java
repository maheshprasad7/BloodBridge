package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.RequestSearchCriteria;

import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link BloodRequest} entities.
 */
public interface BloodRequestRepository {

    BloodRequest save(BloodRequest request);

    Optional<BloodRequest> findById(long id);

    Optional<BloodRequest> findByRequestCode(String requestCode);

    List<BloodRequest> findAll();

    List<BloodRequest> findByHospital(long hospitalId);

    List<BloodRequest> search(RequestSearchCriteria criteria);

    List<BloodRequest> findPublicVerifiedActive(
            BloodGroup bloodGroup,
            BloodComponent component,
            String locationCity,
            RequestPriority priority
    );

    BloodRequest update(BloodRequest request);

    BloodRequest updateFulfilledUnits(long requestId, int fulfilledUnits, RequestStatus newStatus);

    long countRequestsInYear(int year);
}
