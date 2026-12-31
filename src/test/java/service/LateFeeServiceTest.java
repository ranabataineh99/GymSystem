package service;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Requirement #15: Late Fee Calculation Tests")
class LateFeeServiceTest {

    private LateFeeService service;

    @BeforeEach
    void setUp() {
        service = new LateFeeService();
    }

    @ParameterizedTest
    @Tag("EP-BVA")
    @CsvSource({
            "-3,  0.0",
            "4,   0.0",
            "7,   0.0",
            "8,   1.0",
            "15,  8.0",
            "37, 30.0",
            "38, 30.0",
            "45, 30.0"
    })
    void calculateLateFeeCases(int daysLate, double expectedFee) {
        assertEquals(expectedFee, service.calculateLateFee(daysLate));
    }

    @org.junit.jupiter.api.Test
    void daysLateUsesPaymentDateOnlyWhenBeforeToday() {
        java.time.LocalDate due = java.time.LocalDate.of(2027, 1, 1);
        java.time.LocalDate today = java.time.LocalDate.of(2027, 1, 11);
        LateFeeService fees = new LateFeeService();
        assertEquals(10, fees.daysLate(due, null, today));
        assertEquals(4, fees.daysLate(due, due.plusDays(4), today));
        assertEquals(10, fees.daysLate(due, today, today));
    }
}