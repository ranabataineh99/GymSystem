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
}