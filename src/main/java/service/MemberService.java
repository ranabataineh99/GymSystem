package service;

import model.Member;
import repository.MemberRepository;

public class MemberService {
    private static final int MIN_AGE = 16;
    private static final int MAX_AGE = 70;
    private static final String EMAIL_PATTERN = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";

    private final MemberRepository repository;

    public MemberService(MemberRepository repository) {
        this.repository = repository;
    }

    // Requirement 1: register with name and age only
    public String registerMember(String name, int age) {
        validateNameAndAge(name, age);
        repository.save(new Member(name, age));
        return "Registration successful";
    }

    // Requirements 1, 2, 3 together: email and phone are optional
    public String registerMember(String name, int age, String email, String phone) {
        validateNameAndAge(name, age);
        boolean hasEmail = email != null && !email.isEmpty();
        boolean hasPhone = phone != null && !phone.isEmpty();
        if (hasEmail) {
            validateEmail(email);
        }
        if (hasPhone) {
            validatePhone(phone);
        }
        repository.save(new Member(name, age,
                hasEmail ? email : null,
                hasPhone ? phone : null));
        return "Registration successful";
    }

    private void validateNameAndAge(String name, int age) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Name is required");
        }
        if (age < MIN_AGE || age > MAX_AGE) {
            throw new IllegalArgumentException("Age must be between 16 and 70");
        }
    }

    // Requirement 2
    public String validateEmail(String email) {
        if (email == null || !email.contains("@")) {
            throw new IllegalArgumentException("Email must contain @");
        }
        if (!email.matches(EMAIL_PATTERN)) {
            throw new IllegalArgumentException("Email format is invalid");
        }
        if (repository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already exists");
        }
        return "Email is valid";
    }

    // Requirement 3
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