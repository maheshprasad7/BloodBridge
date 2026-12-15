package com.bloodbridge.testdouble;

import com.bloodbridge.domain.model.DonationHistoryRecord;
import com.bloodbridge.infrastructure.repository.DonationHistoryRepository;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory test double for {@link DonationHistoryRepository}.
 */
public class InMemoryDonationHistoryRepository implements DonationHistoryRepository {

    private final Map<Long, DonationHistoryRecord> storage = new LinkedHashMap<>();
    private final AtomicLong sequence = new AtomicLong(1);

    DonationHistoryRecord save(DonationHistoryRecord record) {
        long id = sequence.getAndIncrement();
        DonationHistoryRecord saved = new DonationHistoryRecord(
                id,
                record.getDonationCode(),
                record.getDonorId(),
                record.getRequestId(),
                record.getDonorResponseId(),
                record.getHospitalId(),
                record.getBloodGroup(),
                record.getComponent(),
                record.getDonationDate(),
                record.getUnitsDonated(),
                record.getConfirmedBy(),
                record.getOutcomeNotes(),
                record.getCreatedAt()
        );
        storage.put(id, saved);
        return saved;
    }

    boolean existsByDonorResponseId(long responseId) {
        return storage.values().stream()
                .anyMatch(h -> Long.valueOf(responseId).equals(h.getDonorResponseId()));
    }

    @Override
    public List<DonationHistoryRecord> findByDonorId(long donorId) {
        return storage.values().stream()
                .filter(h -> h.getDonorId().equals(donorId))
                .sorted(Comparator.comparing(DonationHistoryRecord::getDonationDate).reversed())
                .toList();
    }

    @Override
    public List<DonationHistoryRecord> findByHospitalId(long hospitalId) {
        return storage.values().stream()
                .filter(h -> h.getHospitalId().equals(hospitalId))
                .sorted(Comparator.comparing(DonationHistoryRecord::getDonationDate).reversed())
                .toList();
    }
}
