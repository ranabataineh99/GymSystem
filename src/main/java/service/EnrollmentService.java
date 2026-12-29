package service;

import model.Member;
import model.Plan;
import model.Subscription;
import java.time.LocalDate;

public class EnrollmentService {

    public Subscription enroll(Member member, Plan plan, LocalDate startDate,
                               Subscription existingSubscription, LocalDate today) {
        if (member == null) {
            throw new IllegalArgumentException("Member is required");
        }
        if (plan == null) {
            throw new IllegalArgumentException("Plan is required");
        }
        if (existingSubscription != null
                && !existingSubscription.isCancelled()
                && !existingSubscription.getEndDate().isBefore(today)) {
            throw new IllegalArgumentException("Member already has an active subscription");
        }
        LocalDate endDate = startDate.plusMonths(plan.getDurationMonths());
        return new Subscription(startDate, endDate, 0.0);
    }
}