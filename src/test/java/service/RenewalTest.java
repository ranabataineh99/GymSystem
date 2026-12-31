package service;

import model.Member;
import model.Plan;
import model.Subscription;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Renewal creates a new subscription")
class RenewalTest {
    private final EnrollmentService service = new EnrollmentService();
    private final Member member = new Member("Lina", 24);
    private final Plan plan = new Plan("Month", 30, 1);
    private final LocalDate today = LocalDate.of(2027, 1, 20);
    private final Subscription current = new Subscription(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), 30);

    @Test
    @DisplayName("Allowed when it starts after the running subscription")
    void startsAfterCurrent() {
        Subscription next = service.enroll(member, plan, LocalDate.of(2027, 2, 2), current, today);
        assertEquals(LocalDate.of(2027, 3, 2), next.getEndDate());
        assertEquals(LocalDate.of(2027, 2, 1), current.getEndDate());
    }

    @Test
    @DisplayName("Rejected when it overlaps, or when a renewal is already waiting")
    void rejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.enroll(member, plan, current.getEndDate(), current, today));
        Subscription waiting = new Subscription(LocalDate.of(2027, 2, 2), LocalDate.of(2027, 3, 2), 30);
        assertThrows(IllegalArgumentException.class,
                () -> service.enroll(member, plan, LocalDate.of(2027, 3, 3), waiting, today));
    }
}
