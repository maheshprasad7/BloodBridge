package com.bloodbridge.presentation.javafx;

import com.bloodbridge.common.exception.ConfigurationException;
import com.bloodbridge.common.exception.DatabaseException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.enums.RequestStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiPresentationSupportTest {

    @Test
    void validatesDemoSessionInputs() {
        AppSession session = new AppSession("  demo.coordinator ", "Coordinator");
        assertEquals("demo.coordinator", session.getOperatorName());
        assertEquals("Coordinator", session.getRoleLabel());

        assertThrows(ValidationException.class, () -> new AppSession("   ", "Coordinator"));
        assertThrows(ValidationException.class, () -> new AppSession("demo", " "));
    }

    @Test
    void formatsDomainValuesAndDatesConsistently() {
        assertEquals("2026-12-13", UiFormatters.formatDate(LocalDate.of(2026, 12, 13)));
        assertEquals("-", UiFormatters.formatDate(null));
        assertEquals("2026-12-13 09:30", UiFormatters.formatDateTime(LocalDateTime.of(2026, 12, 13, 9, 30)));
        assertTrue(UiFormatters.formatLiveClock(LocalDateTime.of(2026, 12, 16, 9, 45, 12))
                .contains("16 Dec 2026"));
        assertEquals("O+", UiFormatters.formatBloodGroup(BloodGroup.O_POSITIVE));
        assertEquals("Packed Red Blood Cells", UiFormatters.formatComponent(BloodComponent.PACKED_RED_CELLS));
        assertEquals("Blood Bank", UiFormatters.formatHospitalType(HospitalType.BLOOD_BANK));
        assertEquals("PARTIAL", UiFormatters.formatRequestStatus(RequestStatus.PARTIALLY_FULFILLED));
    }

    @Test
    void translatesConfigAndDatabaseExceptionsIntoFriendlyMessages() {
        String configMsg = UiFormatters.toUserFriendlyError(new ConfigurationException("db.url missing"));
        assertTrue(configMsg.contains("Database configuration"));
        assertTrue(configMsg.contains("config/database.properties.example"));

        String dbMsg = UiFormatters.toUserFriendlyError(new DatabaseException("Connection refused"));
        assertTrue(dbMsg.contains("Unable to connect to MySQL database"));
        assertTrue(dbMsg.contains("V2–V4"));
    }

    @Test
    void appContextHandlesMissingDatabaseWithoutFakeFallbackData() {
        AppContext context = new AppContext();
        try {
            context.refreshConnection();
            if (!context.isDatabaseAvailable()) {
                assertNotNull(context.getConnectionErrorMessage());
                assertFalse(context.getConnectionErrorMessage().isBlank());
                assertThrows(IllegalStateException.class, context::getHospitalService);
                assertThrows(IllegalStateException.class, context::getInventoryService);
                assertThrows(IllegalStateException.class, context::getRequestService);
                assertThrows(IllegalStateException.class, context::getMatchingService);
            }
        } finally {
            context.shutdown();
        }
    }
}
