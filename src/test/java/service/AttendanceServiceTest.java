package service;

import java.time.LocalDate;
import model.Member;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Req 16 & 17: Attendance and Monthly Limit")
class AttendanceServiceTest {

    private final AttendanceService service = new AttendanceService();
    private final Member member = new Member("Ali", 25);
    private final LocalDate today = LocalDate.of(2026, 12, 25);

    @Test
    @DisplayName("Req 16: Null member throws exception")
    void nullMember() {
        assertThrows(IllegalArgumentException.class,
                () -> service.recordAttendance(null, today, today, 0));
    }

    @Test
    @DisplayName("Req 16: Null end date or visit date throws exception")
    void nullDates() {
        assertThrows(IllegalStateException.class,
                () -> service.recordAttendance(member, null, today, 0));
        assertThrows(IllegalStateException.class,
                () -> service.recordAttendance(member, today, null, 0));
    }

    @Test
    @DisplayName("Req 16: Expired subscription throws exception")
    void expiredSubscription() {
        assertThrows(IllegalStateException.class,
                () -> service.recordAttendance(member, today.minusDays(1), today, 10));
    }

    @Test
    @DisplayName("Req 17 BVA: 29 visits allowed (boundary)")
    void twentyNineVisitsAllowed() {
        String result = service.recordAttendance(member, today, today, 29);
        assertEquals("Attendance recorded for Ali", result);
    }

    @Test
    @DisplayName("Req 17 BVA: 30 visits rejected (boundary)")
    void thirtyVisitsRejected() {
        assertThrows(IllegalStateException.class,
                () -> service.recordAttendance(member, today.plusDays(5), today, 30));
    }
}