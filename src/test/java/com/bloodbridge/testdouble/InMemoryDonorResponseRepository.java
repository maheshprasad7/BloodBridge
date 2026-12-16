package com.bloodbridge.testdouble;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.domain.enums.DonorResponseStatus;
import com.bloodbridge.domain.model.DonationHistoryRecord;
import com.bloodbridge.domain.model.DonorResponse;
import com.bloodbridge.infrastructure.repository.DonorResponseRepository;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory test double for {@link DonorResponseRepository}.
 */
public class InMemoryDonorResponseRepository implements DonorResponseRepository {

    private final InMemoryDonorRepository donorRepository;
    private final InMemoryDonationHistoryRepository historyRepository;
    private final Map<Long, DonorResponse> responses = new LinkedHashMap<>();
    private final AtomicLong responseSeq = new AtomicLong(1);

    public InMemoryDonorResponseRepository(
            InMemoryDonorRepository donorRepository,
            InMemoryDonationHistoryRepository historyRepository
    ) {
        this.donorRepository = donorRepository;
        this.historyRepository = historyRepository;
    }

    @Override
    public DonorResponse save(DonorResponse response) {
        if (findActiveByDonorAndRequest(response.getDonorId(), response.getRequestId()).isPresent()) {
            throw new DuplicateEntityException("Active volunteer response already exists.");
        }
        long id = responseSeq.getAndIncrement();
        LocalDateTime now = LocalDateTime.now();
        DonorResponse saved = copyOf(response, id, now, now);
        responses.put(id, saved);
        return copyOf(saved, saved.getId(), saved.getCreatedAt(), saved.getUpdatedAt());
    }

    @Override
    public Optional<DonorResponse> findById(long id) {
        DonorResponse found = responses.get(id);
        return Optional.ofNullable(found).map(r -> copyOf(r, r.getId(), r.getCreatedAt(), r.getUpdatedAt()));
    }

    @Override
    public Optional<DonorResponse> findActiveByDonorAndRequest(long donorId, long requestId) {
        return responses.values().stream()
                .filter(r -> r.getDonorId().equals(donorId) && r.getRequestId().equals(requestId))
                .filter(r -> r.getStatus().isActive())
                .findFirst()
                .map(r -> copyOf(r, r.getId(), r.getCreatedAt(), r.getUpdatedAt()));
    }

    @Override
    public List<DonorResponse> findByDonorId(long donorId) {
        return responses.values().stream()
                .filter(r -> r.getDonorId().equals(donorId))
                .sorted(Comparator.comparing(DonorResponse::getId).reversed())
                .map(r -> copyOf(r, r.getId(), r.getCreatedAt(), r.getUpdatedAt()))
                .toList();
    }

    @Override
    public List<DonorResponse> findByRequestId(long requestId) {
        return responses.values().stream()
                .filter(r -> r.getRequestId().equals(requestId))
                .sorted(Comparator.comparing(DonorResponse::getId))
                .map(r -> copyOf(r, r.getId(), r.getCreatedAt(), r.getUpdatedAt()))
                .toList();
    }

    @Override
    public List<DonorResponse> findAll() {
        return responses.values().stream()
                .sorted(Comparator.comparing(DonorResponse::getId).reversed())
                .map(r -> copyOf(r, r.getId(), r.getCreatedAt(), r.getUpdatedAt()))
                .toList();
    }

    @Override
    public DonorResponse update(DonorResponse response) {
        DonorResponse existing = responses.get(response.getId());
        if (existing == null) {
            throw new EntityNotFoundException("Donor response not found with id=" + response.getId());
        }
        DonorResponse updated = copyOf(response, existing.getId(), existing.getCreatedAt(), LocalDateTime.now());
        responses.put(existing.getId(), updated);
        return copyOf(updated, updated.getId(), updated.getCreatedAt(), updated.getUpdatedAt());
    }

    @Override
    public DonationHistoryRecord confirmCompletedDonationAtomically(
            DonorResponse completedResponse,
            DonationHistoryRecord historyRecord
    ) {
        DonorResponse existing = responses.get(completedResponse.getId());
        if (existing == null || existing.getStatus() != DonorResponseStatus.ACCEPTED) {
            throw new BusinessRuleException("Donor response must be ACCEPTED before completion.");
        }
        if (historyRepository.existsByDonorResponseId(completedResponse.getId())) {
            throw new DuplicateEntityException("Donation already recorded for this response.");
        }

        update(completedResponse);
        DonationHistoryRecord savedHist = historyRepository.save(new DonationHistoryRecord(
                null,
                historyRecord.getDonationCode(),
                historyRecord.getDonorId(),
                historyRecord.getRequestId(),
                historyRecord.getDonorResponseId(),
                historyRecord.getHospitalId(),
                historyRecord.getBloodGroup(),
                historyRecord.getComponent(),
                historyRecord.getDonationDate(),
                historyRecord.getUnitsDonated(),
                historyRecord.getConfirmedBy(),
                historyRecord.getOutcomeNotes(),
                LocalDateTime.now()
        ));
        donorRepository.updateLastDonationDate(historyRecord.getDonorId(), historyRecord.getDonationDate());
        return savedHist;
    }

    private static DonorResponse copyOf(
            DonorResponse source,
            Long id,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        return new DonorResponse(
                id,
                source.getResponseCode(),
                source.getDonorId(),
                source.getRequestId(),
                source.getStatus(),
                source.isShareContactConsent(),
                source.getDonorMessage(),
                source.getHospitalNotes(),
                source.getReviewedBy(),
                source.getRespondedAt(),
                source.getReviewedAt(),
                source.getCompletedAt(),
                createdAt,
                updatedAt
        );
    }
}
