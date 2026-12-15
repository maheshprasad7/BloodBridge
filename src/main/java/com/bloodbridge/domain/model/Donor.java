package com.bloodbridge.domain.model;

import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Domain entity representing a registered volunteer blood donor.
 * Contact details are stored securely and shared with hospitals only when consent is granted.
 */
public class Donor {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^[+0-9()\\-\\s]{7,30}$");

    private Long id;
    private String donorCode;
    private String fullName;
    private BloodGroup bloodGroup;
    private String city;
    private String state;
    private String postalCode;
    private String contactNumber;
    private String email;
    private DonorAvailabilityStatus availabilityStatus;
    private boolean consentToShareContact;
    private LocalDate lastDonationDate;
    private String notes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Donor(
            String donorCode,
            String fullName,
            BloodGroup bloodGroup,
            String city,
            String state,
            String postalCode,
            String contactNumber,
            String email,
            DonorAvailabilityStatus availabilityStatus,
            boolean consentToShareContact,
            String notes
    ) {
        this(
                null,
                donorCode,
                fullName,
                bloodGroup,
                city,
                state,
                postalCode,
                contactNumber,
                email,
                availabilityStatus != null ? availabilityStatus : DonorAvailabilityStatus.AVAILABLE,
                consentToShareContact,
                null,
                notes,
                null,
                null
        );
    }

    public Donor(
            Long id,
            String donorCode,
            String fullName,
            BloodGroup bloodGroup,
            String city,
            String state,
            String postalCode,
            String contactNumber,
            String email,
            DonorAvailabilityStatus availabilityStatus,
            boolean consentToShareContact,
            LocalDate lastDonationDate,
            String notes,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.donorCode = donorCode != null ? trimToNull(donorCode.toUpperCase()) : null;
        this.fullName = trimToNull(fullName);
        this.bloodGroup = bloodGroup;
        this.city = trimToNull(city);
        this.state = trimToNull(state);
        this.postalCode = trimToNull(postalCode);
        this.contactNumber = trimToNull(contactNumber);
        this.email = email != null ? trimToNull(email.toLowerCase()) : null;
        this.availabilityStatus = availabilityStatus != null
                ? availabilityStatus
                : DonorAvailabilityStatus.AVAILABLE;
        this.consentToShareContact = consentToShareContact;
        this.lastDonationDate = lastDonationDate;
        this.notes = trimToNull(notes);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void validate(LocalDate referenceDate) {
        Objects.requireNonNull(referenceDate, "Reference date must not be null");
        requireText(fullName, "Donor full name", 120);
        if (bloodGroup == null) {
            throw new ValidationException("Donor blood group is mandatory.");
        }
        requireText(city, "City", 100);
        requireText(state, "State", 100);
        requireText(postalCode, "Postal code", 20);
        validatePhone(contactNumber);
        validateEmail(email);
        if (availabilityStatus == null) {
            throw new ValidationException("Donor availability status is mandatory.");
        }
        if (donorCode != null && donorCode.length() > 40) {
            throw new ValidationException("Donor code must not exceed 40 characters.");
        }
        if (notes != null && notes.length() > 500) {
            throw new ValidationException("Notes must not exceed 500 characters.");
        }
        if (lastDonationDate != null && lastDonationDate.isAfter(referenceDate)) {
            throw new ValidationException("Last donation date cannot be in the future.");
        }
    }

    public void updateProfile(
            String fullName,
            BloodGroup bloodGroup,
            String city,
            String state,
            String postalCode,
            String contactNumber,
            String email,
            DonorAvailabilityStatus availabilityStatus,
            boolean consentToShareContact,
            String notes,
            LocalDate referenceDate
    ) {
        this.fullName = trimToNull(fullName);
        this.bloodGroup = bloodGroup;
        this.city = trimToNull(city);
        this.state = trimToNull(state);
        this.postalCode = trimToNull(postalCode);
        this.contactNumber = trimToNull(contactNumber);
        this.email = email != null ? trimToNull(email.toLowerCase()) : null;
        this.availabilityStatus = availabilityStatus != null ? availabilityStatus : this.availabilityStatus;
        this.consentToShareContact = consentToShareContact;
        this.notes = trimToNull(notes);
        validate(referenceDate);
    }

    public void updateLastDonationDate(LocalDate donationDate) {
        this.lastDonationDate = donationDate;
    }

    public void assignDonorCodeIfMissing(String generatedCode) {
        if (this.donorCode == null || this.donorCode.isBlank()) {
            this.donorCode = generatedCode;
        }
    }

    private static void validateEmail(String value) {
        requireText(value, "Email address", 150);
        if (!EMAIL_PATTERN.matcher(value).matches()) {
            throw new ValidationException("Invalid donor email address format: " + value);
        }
    }

    private static void validatePhone(String value) {
        requireText(value, "Contact number", 30);
        if (!PHONE_PATTERN.matcher(value).matches()
                || value.chars().filter(Character::isDigit).count() < 7) {
            throw new ValidationException("Contact number must contain at least 7 valid phone digits.");
        }
    }

    private static void requireText(String value, String label, int maxLen) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(label + " must not be empty.");
        }
        if (value.length() > maxLen) {
            throw new ValidationException(label + " must not exceed " + maxLen + " characters.");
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

    public String getDonorCode() {
        return donorCode;
    }

    public String getFullName() {
        return fullName;
    }

    public BloodGroup getBloodGroup() {
        return bloodGroup;
    }

    public String getCity() {
        return city;
    }

    public String getState() {
        return state;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public String getContactNumber() {
        return contactNumber;
    }

    public String getEmail() {
        return email;
    }

    public DonorAvailabilityStatus getAvailabilityStatus() {
        return availabilityStatus;
    }

    public boolean isConsentToShareContact() {
        return consentToShareContact;
    }

    public LocalDate getLastDonationDate() {
        return lastDonationDate;
    }

    public String getNotes() {
        return notes;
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
        if (!(o instanceof Donor other)) return false;
        if (id != null && other.id != null) {
            return Objects.equals(id, other.id);
        }
        return Objects.equals(email, other.email);
    }

    @Override
    public int hashCode() {
        return id != null ? Objects.hash(id) : Objects.hash(email);
    }
}
