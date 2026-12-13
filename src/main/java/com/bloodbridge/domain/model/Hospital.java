package com.bloodbridge.domain.model;

import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.HospitalType;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Domain entity representing a hospital, trauma center, or blood bank
 * registered in the BloodBridge network.
 */
public class Hospital {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^[+0-9()\\-\\s]{7,30}$");

    private Long id;
    private String hospitalCode;
    private String name;
    private HospitalType hospitalType;
    private String address;
    private String city;
    private String state;
    private String postalCode;
    private double latitude;
    private double longitude;
    private String contactNumber;
    private String email;
    private boolean active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * Creates a new active hospital ready for registration.
     */
    public Hospital(
            String hospitalCode,
            String name,
            HospitalType hospitalType,
            String address,
            String city,
            String state,
            String postalCode,
            String contactNumber,
            String email
    ) {
        this(
                null,
                hospitalCode,
                name,
                hospitalType != null ? hospitalType : HospitalType.HOSPITAL,
                address,
                city,
                state,
                postalCode,
                0.0,
                0.0,
                contactNumber,
                email,
                true,
                null,
                null
        );
    }

    /**
     * Full constructor used for hydrating persisted hospitals or specifying coordinates.
     */
    public Hospital(
            Long id,
            String hospitalCode,
            String name,
            HospitalType hospitalType,
            String address,
            String city,
            String state,
            String postalCode,
            double latitude,
            double longitude,
            String contactNumber,
            String email,
            boolean active,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.hospitalCode = hospitalCode != null ? hospitalCode.trim().toUpperCase() : null;
        this.name = trimToNull(name);
        this.hospitalType = hospitalType != null ? hospitalType : HospitalType.HOSPITAL;
        this.address = trimToNull(address);
        this.city = trimToNull(city);
        this.state = trimToNull(state);
        this.postalCode = trimToNull(postalCode);
        this.latitude = latitude;
        this.longitude = longitude;
        this.contactNumber = trimToNull(contactNumber);
        this.email = email != null ? trimToNull(email.toLowerCase()) : null;
        this.active = active;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /**
     * Validates all required fields and format constraints for this hospital.
     *
     * @throws ValidationException if any field violates domain rules
     */
    public void validate() {
        requireText(name, "Hospital name", 150);
        requireText(address, "Hospital address", 255);
        requireText(city, "City", 100);
        requireText(state, "State", 100);
        requireText(postalCode, "Postal code", 20);
        validateContactNumber(contactNumber);
        validateEmail(email);

        if (hospitalCode != null && hospitalCode.length() > 32) {
            throw new ValidationException("Hospital code must not exceed 32 characters.");
        }
        if (latitude < -90.0 || latitude > 90.0) {
            throw new ValidationException("Latitude must be between -90.0 and 90.0.");
        }
        if (longitude < -180.0 || longitude > 180.0) {
            throw new ValidationException("Longitude must be between -180.0 and 180.0.");
        }
    }

    /**
     * Updates mutable profile fields of this hospital and validates the new state.
     */
    public void updateDetails(
            String name,
            HospitalType hospitalType,
            String address,
            String city,
            String state,
            String postalCode,
            String contactNumber,
            String email
    ) {
        this.name = trimToNull(name);
        if (hospitalType != null) {
            this.hospitalType = hospitalType;
        }
        this.address = trimToNull(address);
        this.city = trimToNull(city);
        this.state = trimToNull(state);
        this.postalCode = trimToNull(postalCode);
        this.contactNumber = trimToNull(contactNumber);
        this.email = email != null ? trimToNull(email.toLowerCase()) : null;
        validate();
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    private static void validateEmail(String value) {
        requireText(value, "Email address", 150);
        if (!EMAIL_PATTERN.matcher(value).matches()) {
            throw new ValidationException("Invalid hospital email address format: " + value);
        }
    }

    private static void validateContactNumber(String value) {
        requireText(value, "Contact number", 30);
        if (!PHONE_PATTERN.matcher(value).matches()) {
            throw new ValidationException("Contact number contains invalid characters or length.");
        }
        long digitCount = value.chars().filter(Character::isDigit).count();
        if (digitCount < 7) {
            throw new ValidationException("Contact number must contain at least 7 digits.");
        }
    }

    private static void requireText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(fieldName + " must not be empty.");
        }
        if (value.length() > maxLength) {
            throw new ValidationException(fieldName + " must not exceed " + maxLength + " characters.");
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

    public void assignId(Long id) {
        this.id = id;
    }

    public String getHospitalCode() {
        return hospitalCode;
    }

    public void assignHospitalCodeIfMissing(String generatedCode) {
        if (this.hospitalCode == null || this.hospitalCode.isBlank()) {
            this.hospitalCode = generatedCode;
        }
    }

    public String getName() {
        return name;
    }

    public HospitalType getHospitalType() {
        return hospitalType;
    }

    public String getAddress() {
        return address;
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

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public String getContactNumber() {
        return contactNumber;
    }

    public String getEmail() {
        return email;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Hospital other)) return false;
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
