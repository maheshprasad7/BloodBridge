package com.bloodbridge.testdouble;

import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.RequestSearchCriteria;
import com.bloodbridge.infrastructure.repository.BloodRequestRepository;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Simple in-memory test double for {@link BloodRequestRepository} used in unit tests.
 */
public class InMemoryBloodRequestRepository implements BloodRequestRepository {

    private final Map<Long, BloodRequest> storage = new LinkedHashMap<>();
    private final AtomicLong sequence = new AtomicLong(1);

    @Override
    public BloodRequest save(BloodRequest request) {
        if (findByRequestCode(request.getRequestCode()).isPresent()) {
            throw new DuplicateEntityException("Duplicate blood request code: " + request.getRequestCode());
        }
        long id = sequence.getAndIncrement();
        LocalDateTime now = LocalDateTime.now();
        BloodRequest saved = copyOf(request, id, now, now);
        storage.put(id, saved);
        return copyOf(saved, saved.getId(), saved.getCreatedAt(), saved.getUpdatedAt());
    }

    @Override
    public Optional<BloodRequest> findById(long id) {
        BloodRequest found = storage.get(id);
        return Optional.ofNullable(found).map(r -> copyOf(r, r.getId(), r.getCreatedAt(), r.getUpdatedAt()));
    }

    @Override
    public Optional<BloodRequest> findByRequestCode(String requestCode) {
        if (requestCode == null) {
            return Optional.empty();
        }
        return storage.values().stream()
                .filter(r -> requestCode.equalsIgnoreCase(r.getRequestCode()))
                .findFirst()
                .map(r -> copyOf(r, r.getId(), r.getCreatedAt(), r.getUpdatedAt()));
    }

    @Override
    public List<BloodRequest> findAll() {
        return storage.values().stream()
                .sorted(Comparator.comparing(BloodRequest::getId).reversed())
                .map(r -> copyOf(r, r.getId(), r.getCreatedAt(), r.getUpdatedAt()))
                .toList();
    }

    @Override
    public List<BloodRequest> findByHospital(long hospitalId) {
        return search(new RequestSearchCriteria(hospitalId, null, null, null, null));
    }

    @Override
    public List<BloodRequest> search(RequestSearchCriteria criteria) {
        return storage.values().stream()
                .filter(r -> criteria.hospitalId() == null || r.getHospitalId().equals(criteria.hospitalId()))
                .filter(r -> criteria.bloodGroup() == null || r.getBloodGroup() == criteria.bloodGroup())
                .filter(r -> criteria.component() == null || r.getComponent() == criteria.component())
                .filter(r -> criteria.priority() == null || r.getPriority() == criteria.priority())
                .filter(r -> criteria.status() == null || r.getStatus() == criteria.status())
                .sorted(Comparator.comparing(BloodRequest::getId).reversed())
                .map(r -> copyOf(r, r.getId(), r.getCreatedAt(), r.getUpdatedAt()))
                .toList();
    }

    @Override
    public List<BloodRequest> findPublicVerifiedActive(
            BloodGroup bloodGroup,
            BloodComponent component,
            String locationCity,
            RequestPriority priority
    ) {
        String cityNeedle = locationCity != null ? locationCity.trim().toLowerCase() : "";
        return storage.values().stream()
                .filter(BloodRequest::isPubliclyVisibleToDonors)
                .filter(r -> bloodGroup == null || r.getBloodGroup() == bloodGroup)
                .filter(r -> component == null || r.getComponent() == component)
                .filter(r -> cityNeedle.isEmpty() || (r.getLocationCity() != null
                        && r.getLocationCity().toLowerCase().contains(cityNeedle)))
                .filter(r -> priority == null || r.getPriority() == priority)
                .sorted(Comparator.comparing(BloodRequest::getId).reversed())
                .map(r -> copyOf(r, r.getId(), r.getCreatedAt(), r.getUpdatedAt()))
                .toList();
    }

    @Override
    public BloodRequest update(BloodRequest request) {
        BloodRequest existing = storage.get(request.getId());
        if (existing == null) {
            throw new EntityNotFoundException("Blood request not found with id=" + request.getId());
        }
        BloodRequest updated = copyOf(request, existing.getId(), existing.getCreatedAt(), LocalDateTime.now());
        storage.put(existing.getId(), updated);
        return copyOf(updated, updated.getId(), updated.getCreatedAt(), updated.getUpdatedAt());
    }

    @Override
    public BloodRequest updateFulfilledUnits(long requestId, int fulfilledUnits, RequestStatus newStatus) {
        BloodRequest existing = storage.get(requestId);
        if (existing == null) {
            throw new EntityNotFoundException("Blood request not found with id=" + requestId);
        }
        BloodRequest updated = new BloodRequest(
                existing.getId(),
                existing.getRequestCode(),
                existing.getRequestSource(),
                existing.getHospitalId(),
                existing.getLocationCity(),
                existing.getSubmittedByName(),
                existing.getSubmittedByContact(),
                existing.getBloodGroup(),
                existing.getComponent(),
                existing.getRequestedUnits(),
                fulfilledUnits,
                existing.getPriority(),
                newStatus,
                existing.getVerificationStatus(),
                existing.getVerifiedBy(),
                existing.getVerifiedAt(),
                existing.getVerificationNotes(),
                existing.getReason(),
                existing.getRequiredBy(),
                existing.getCreatedAt(),
                LocalDateTime.now()
        );
        storage.put(requestId, updated);
        return copyOf(updated, updated.getId(), updated.getCreatedAt(), updated.getUpdatedAt());
    }

    @Override
    public long countRequestsInYear(int year) {
        String prefix = "BR-" + year + "-";
        return storage.values().stream()
                .filter(r -> r.getRequestCode() != null && r.getRequestCode().startsWith(prefix))
                .count();
    }

    private static BloodRequest copyOf(
            BloodRequest source,
            Long id,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        return new BloodRequest(
                id,
                source.getRequestCode(),
                source.getRequestSource(),
                source.getHospitalId(),
                source.getLocationCity(),
                source.getSubmittedByName(),
                source.getSubmittedByContact(),
                source.getBloodGroup(),
                source.getComponent(),
                source.getRequestedUnits(),
                source.getFulfilledUnits(),
                source.getPriority(),
                source.getStatus(),
                source.getVerificationStatus(),
                source.getVerifiedBy(),
                source.getVerifiedAt(),
                source.getVerificationNotes(),
                source.getReason(),
                source.getRequiredBy(),
                createdAt,
                updatedAt
        );
    }
}
