package com.bloodbridge.presentation.javafx;

import com.bloodbridge.common.exception.BloodBridgeException;
import com.bloodbridge.common.exception.ConfigurationException;
import com.bloodbridge.common.exception.DatabaseException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Pure formatting and user-facing error translation helpers for the JavaFX presentation layer.
 */
public final class UiFormatters {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter LIVE_CLOCK_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy  hh:mm:ss a");

    private UiFormatters() {
    }

    public static String formatDate(LocalDate date) {
        return date != null ? DATE_FMT.format(date) : "-";
    }

    public static String formatDateTime(LocalDateTime dateTime) {
        return dateTime != null ? DATE_TIME_FMT.format(dateTime) : "-";
    }

    public static String formatLiveClock(LocalDateTime dateTime) {
        return dateTime != null ? LIVE_CLOCK_FMT.format(dateTime) : "-";
    }

    public static String formatBloodGroup(BloodGroup group) {
        return group != null ? group.displayLabel() : "-";
    }

    public static String formatComponent(BloodComponent component) {
        return component != null ? component.displayName() : "-";
    }

    public static String formatHospitalType(HospitalType type) {
        if (type == null) {
            return "-";
        }
        return switch (type) {
            case HOSPITAL -> "Hospital";
            case BLOOD_BANK -> "Blood Bank";
            case TRAUMA_CENTER -> "Trauma Center";
        };
    }

    public static String formatInventoryStatus(InventoryStatus status) {
        return status != null ? status.name() : "-";
    }

    public static String formatPriority(RequestPriority priority) {
        return priority != null ? priority.name() : "-";
    }

    public static String formatRequestStatus(RequestStatus status) {
        if (status == null) {
            return "-";
        }
        return status == RequestStatus.PARTIALLY_FULFILLED ? "PARTIAL" : status.name();
    }

    /**
     * Converts backend exceptions into concise, actionable messages for desktop users.
     */
    public static String toUserFriendlyError(Throwable error) {
        if (error == null) {
            return "An unexpected error occurred.";
        }
        Throwable root = error;
        while (root.getCause() != null && !(root instanceof BloodBridgeException)) {
            root = root.getCause();
        }
        if (root instanceof ConfigurationException) {
            return "Database configuration is missing or invalid: " + root.getMessage()
                    + " Copy config/database.properties.example to config/database.properties "
                    + "or set BLOODBRIDGE_DB_URL, BLOODBRIDGE_DB_USER, and BLOODBRIDGE_DB_PASSWORD.";
        }
        if (root instanceof DatabaseException) {
            return "Unable to connect to MySQL database: " + root.getMessage()
                    + " Ensure MySQL 8+ is running and schema/migrations V2–V4 are applied.";
        }
        if (root.getMessage() != null && !root.getMessage().isBlank()) {
            return root.getMessage();
        }
        return root.getClass().getSimpleName();
    }
}
