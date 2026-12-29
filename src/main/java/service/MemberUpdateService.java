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
        return new Member(newName.trim(), newAge, member.getEmail(), member.getPhone());
    }

    public Member updateMember(Member member, String newName, int newAge, String newEmail, String newPhone) {
        Member updated = updateMember(member, newName, newAge);
        String email = (newEmail == null || newEmail.trim().isEmpty()) ? updated.getEmail() : newEmail.trim();
        String phone = (newPhone == null || newPhone.trim().isEmpty()) ? updated.getPhone() : newPhone.trim();
        return new Member(updated.getName(), updated.getAge(), email, phone);
    }
}