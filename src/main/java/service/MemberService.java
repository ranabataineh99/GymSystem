package service;

import model.Member;
import repository.MemberRepository;

public class MemberService {
    private static final int MIN_AGE = 16;
    private static final int MAX_AGE = 70;

    private final MemberRepository repository;

    public MemberService(MemberRepository repository) {
        this.repository = repository;
    }

    public String registerMember(String name, int age) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Name is required");
        }
        if (age < MIN_AGE || age > MAX_AGE) {
            throw new IllegalArgumentException("Age must be between 16 and 70");
        }
        repository.save(new Member(name, age));
        return "Registration successful";
    }
    public String validateEmail(String email) {
        if (email == null || !email.contains("@")) {
            throw new IllegalArgumentException("Email must contain @");
        }
        if (repository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already exists");
        }
        return "Email is valid";
    }
    public String validatePhone(String phone) {
        if (phone == null || phone.length() != 10) {
            throw new IllegalArgumentException("Phone must be exactly 10 digits");
        }
        for (char c : phone.toCharArray()) {
            if (!Character.isDigit(c)) {
                throw new IllegalArgumentException("Phone must contain digits only");
            }
        }
        return "Phone is valid";
    }
}