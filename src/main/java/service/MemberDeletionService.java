package service;

import model.Member;

public class MemberDeletionService {

    public String deleteMember(Member member, boolean hasActiveSubscription) {
        if (member == null) {
            throw new IllegalArgumentException("Member must exist");
        }
        if (hasActiveSubscription) {
            throw new IllegalStateException("Cannot delete member with active subscription");
        }
        return "Member deleted: " + member.getName();
    }

    /** A member who still owes money stays, even after the subscription has ended. */
    public String deleteMember(Member member, boolean hasActiveSubscription, double outstanding) {
        String message = deleteMember(member, hasActiveSubscription);
        if (outstanding > 0) {
            throw new IllegalStateException(String.format("Cannot delete member: %.2f JOD still owed", outstanding));
        }
        return message;
    }
}