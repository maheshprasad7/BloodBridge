package com.bloodbridge.domain.model;

import com.bloodbridge.common.exception.InvalidStateTransitionException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.DonorResponseStatus;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Domain entity representing a donor's volunteer response ("I'm willing to donate")
 * to a verified blood request.
 */
public class DonorResponse {

    private Long id;
    private String responseCode;
    private Long donorId;
    private Long requestId;
    private DonorResponseStatus status;
    private boolean shareContactConsent;
    private String donorMessage;
    private String hospitalNotes;
    private String reviewedBy;
    private LocalDateTime respondedAt;
    private LocalDateTime reviewedAt;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public DonorResponse(
            String responseCode,
            Long donorId,
            Long requestId,
            boolean shareContactConsent,
            String donorMessage,
            LocalDateTime respondedAt
    ) {
        this(
                null,
                responseCode,
                donorId,
                requestId,
                DonorResponseStatus.PENDING,
                shareContactConsent,
                donorMessage,
                null,
                null,
                respondedAt,
                null,
                null,
                null,
                null
        );
    }

    public DonorResponse(
            Long id,
            String responseCode,
            Long donorId,
            Long requestId,
            DonorResponseStatus status,
            boolean shareContactConsent,
            String donorMessage,
            String hospitalNotes,
            String reviewedBy,
            LocalDateTime respondedAt,
            LocalDateTime reviewedAt,
            LocalDateTime completedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.responseCode = trimToNull(responseCode);
        this.donorId = donorId;
        this.requestId = requestId;
        this.status = status != null ? status : DonorResponseStatus.PENDING;
        this.shareContactConsent = shareContactConsent;
        this.donorMessage = trimToNull(donorMessage);
        this.hospitalNotes = trimToNull(hospitalNotes);
        this.reviewedBy = trimToNull(reviewedBy);
        this.respondedAt = respondedAt;
        this.reviewedAt = reviewedAt;
        this.completedAt = completedAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void validate() {
        if (donorId == null || donorId <= 0) {
            throw new ValidationException("Donor ID must be positive.");
        }
        if (requestId == null || requestId <= 0) {
            throw new ValidationException("Request ID must be positive.");
        }
        if (responseCode != null && responseCode.length() > 40) {
            throw new ValidationException("Response code must not exceed 40 characters.");
        }
        if (donorMessage != null && donorMessage.length() > 500) {
            throw new ValidationException("Donor message must not exceed 500 characters.");
        }
    }

    public void withdraw() {
        if (!status.canTransitionTo(DonorResponseStatus.WITHDRAWN)) {
            throw new InvalidStateTransitionException(
                    "Cannot withdraw response in status " + status + "."
            );
        }
        this.status = DonorResponseStatus.WITHDRAWN;
    }

    public void updateByHospital(
            DonorResponseStatus targetStatus,
            String reviewerName,
            String notes,
            LocalDateTime reviewedAt
    ) {
        if (targetStatus == null || targetStatus == DonorResponseStatus.WITHDRAWN
                || targetStatus == DonorResponseStatus.COMPLETED || targetStatus == DonorResponseStatus.PENDING) {
            throw new InvalidStateTransitionException(
                    "Hospital coordination can transition responses only to CONTACTED, ACCEPTED, or DECLINED."
            );
        }
        if (!this.status.canTransitionTo(targetStatus)) {
            throw new InvalidStateTransitionException(
                    "Invalid donor response transition from " + this.status + " to " + targetStatus + "."
            );
        }
        if (reviewerName == null || reviewerName.isBlank()) {
            throw new ValidationException("Reviewer name is required to update a donor response.");
        }
        this.status = targetStatus;
        this.reviewedBy = reviewerName.trim();
        this.hospitalNotes = trimToNull(notes);
        this.reviewedAt = reviewedAt != null ? reviewedAt : LocalDateTime.now();
    }

    public void markCompleted(String confirmedBy, String outcomeNotes, LocalDateTime completedAt) {
        if (this.status != DonorResponseStatus.ACCEPTED) {
            throw new InvalidStateTransitionException(
                    "Only an ACCEPTED donor response can be confirmed as COMPLETED; current status is " + this.status + "."
            );
        }
        if (confirmedBy == null || confirmedBy.isBlank()) {
            throw new ValidationException("Hospital confirmation operator name is required.");
        }
        this.status = DonorResponseStatus.COMPLETED;
        this.reviewedBy = confirmedBy.trim();
        if (outcomeNotes != null && !outcomeNotes.isBlank()) {
            this.hospitalNotes = outcomeNotes.trim();
        }
        this.completedAt = completedAt != null ? completedAt : LocalDateTime.now();
    }

    public void assignResponseCodeIfMissing(String code) {
        if (this.responseCode == null || this.responseCode.isBlank()) {
            this.responseCode = code;
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public Long getId() {
        return id;
    }

    public String getResponseCode() {
        return responseCode;
    }

    public Long getDonorId() {
        return donorId;
    }

    public Long getRequestId() {
        return requestId;
    }

    public DonorResponseStatus getStatus() {
        return status;
    }

    public boolean isShareContactConsent() {
        return shareContactConsent;
    }

    public String getDonorMessage() {
        return donorMessage;
    }

    public String getHospitalNotes() {
        return hospitalNotes;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public LocalDateTime getRespondedAt() {
        return respondedAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DonorResponse other)) return false;
        return Objects.equals(responseCode, other.responseCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(responseCode);
    }
}
