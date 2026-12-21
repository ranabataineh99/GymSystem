package service;

import model.Member;

public class MemberUpdateService {

    public Member updateMember(Member member, String newName, int newAge) {
        if (member == null) {
            throw new IllegalArgumentException("Member not found");
        }
        if (newName == null || newName.trim().isEmpty()) {
            throw new IllegalArgumentException("Name is required");
        }
        if (newAge < 16 || newAge > 70) {
            throw new IllegalArgumentException("Age must be between 16 and 70");
        }
        return new Member(newName.trim(), newAge);
    }
}
