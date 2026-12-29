package service;

import model.Member;
import model.Plan;
import model.Subscription;
import org.junit.jupiter.api.*;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Requirements #7 & #8: Enrollment Service Tests")
class EnrollmentServiceTest {

    private EnrollmentService service;
    private Member member;
    private LocalDate startDate;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        service = new EnrollmentService();
        member = new Member("Sara Ali", 25);
        startDate = LocalDate.of(2026, 6, 1);
        today = LocalDate.of(2026, 6, 1);
    }

    @Test
    @Tag("Req7")
    void enrollValidPlanCalculatesEndDate() {
        Plan plan = new Plan("Quarterly", 60.0, 3);
        Subscription sub = service.enroll(member, plan, startDate, null, today);
        assertEquals(startDate, sub.getStartDate());
        assertEquals(LocalDate.of(2026, 9, 1), sub.getEndDate());
    }

    @Test
    @Tag("Req7")
    void enrollBoundaryDurationsAndYearRollover() {
        assertEquals(LocalDate.of(2026, 7, 1),
                service.enroll(member, new Plan("1m", 20.0, 1), startDate, null, today).getEndDate());
        assertEquals(LocalDate.of(2027, 6, 1),
                service.enroll(member, new Plan("12m", 200.0, 12), startDate, null, today).getEndDate());
        assertEquals(LocalDate.of(2027, 1, 1),
                service.enroll(member, new Plan("1m", 20.0, 1), LocalDate.of(2026, 12, 1), null, today).getEndDate());
    }

    @Test
    @Tag("Req7")
    void enrollNullMemberThrows() {
        Plan plan = new Plan("Quarterly", 60.0, 3);
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.enroll(null, plan, startDate, null, today));
        assertEquals("Member is required", ex.getMessage());
    }

    @Test
    @Tag("Req7")
    void enrollNullPlanThrows() {
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.enroll(member, null, startDate, null, today));
        assertEquals("Plan is required", ex.getMessage());
    }

    @Test
    @Tag("Req8")
    void enrollWithExpiredSubscriptionAllowed() {
        Plan plan = new Plan("Monthly", 25.0, 1);
        Subscription expired = new Subscription(LocalDate.of(2026, 5, 31));
        Subscription result = service.enroll(member, plan, startDate, expired, today);
        assertEquals(LocalDate.of(2026, 7, 1), result.getEndDate());
    }

    @Test
    @Tag("Req8")
    void enrollWithCancelledSubscriptionAllowed() {
        Plan plan = new Plan("Monthly", 25.0, 1);
        Subscription cancelled = new Subscription(LocalDate.of(2026, 5, 15), LocalDate.of(2026, 6, 15), 25.0);
        cancelled.setCancelled(true);
        Subscription result = service.enroll(member, plan, startDate, cancelled, today);
        assertEquals(startDate, result.getStartDate());
        assertEquals(LocalDate.of(2026, 7, 1), result.getEndDate());
    }

    @Test
    @Tag("Req8")
    void enrollEndingTodayRejectedAsActive() {
        Plan plan = new Plan("Monthly", 25.0, 1);
        Subscription activeToday = new Subscription(LocalDate.of(2026, 6, 1));
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.enroll(member, plan, startDate, activeToday, today));
        assertEquals("Member already has an active subscription", ex.getMessage());
    }

    @Test
    @Tag("Req8")
    void enrollWithFutureActiveSubscriptionRejected() {
        Plan plan = new Plan("Monthly", 25.0, 1);
        Subscription active = new Subscription(LocalDate.of(2026, 6, 15));
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.enroll(member, plan, startDate, active, today));
        assertEquals("Member already has an active subscription", ex.getMessage());
    }
}