package service;

import java.time.LocalDate;
import model.Member;

public class AttendanceService {

    public static final int MAX_MONTHLY_VISITS = 30;

    public String recordAttendance(Member member, LocalDate subscriptionEndDate, LocalDate visitDate, int monthlyVisits) {
        if (member == null) {
            throw new IllegalArgumentException("Member must exist");
        }
        if (subscriptionEndDate == null || visitDate == null || visitDate.isAfter(subscriptionEndDate)) {
            throw new IllegalStateException("Subscription is not active");
        }
        if (monthlyVisits >= MAX_MONTHLY_VISITS) {
            throw new IllegalStateException("Monthly attendance limit reached");
        }
        return "Attendance recorded for " + member.getName();
    }
}