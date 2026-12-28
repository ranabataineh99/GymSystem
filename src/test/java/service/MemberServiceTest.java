package service;

import model.Member;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import repository.MemberRepository;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Members: Requirements 1, 2 and 3")
class MemberServiceTest {

    // Fake repository: stores data in lists instead of a real database
    static class FakeMemberRepository implements MemberRepository {
        List<Member> members = new ArrayList<>();
        List<String> emails = new ArrayList<>();

        @Override
        public void save(Member member) {
            members.add(member);
        }

        @Override
        public boolean existsByEmail(String email) {
            return emails.contains(email);
        }
    }

    private FakeMemberRepository repository;
    private MemberService service;

    @BeforeEach
    void setUp() {
        repository = new FakeMemberRepository();
        service = new MemberService(repository);
    }

    // ===================== Requirement 1 =====================
    @Nested
    @DisplayName("Req 1: Equivalence partitions")
    class Req1EquivalenceTests {

        @Test
        @Tag("equivalence")
        @DisplayName("EP1: valid name and age")
        void validInput() {
            assertEquals("Registration successful",
                    service.registerMember("Sara Ali", 30));
            assertEquals(1, repository.members.size());
        }

        @ParameterizedTest(name = "EP2-4: invalid name [{0}]")
        @NullSource
        @ValueSource(strings = {"", "   "})
        @Tag("equivalence")
        void invalidName(String name) {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.registerMember(name, 30));
            assertEquals("Name is required", ex.getMessage());
            assertEquals(0, repository.members.size());
        }

        @ParameterizedTest(name = "EP5-6: invalid age {0}")
        @ValueSource(ints = {10, 80})
        @Tag("equivalence")
        void invalidAge(int age) {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.registerMember("Sara Ali", age));
            assertEquals("Age must be between 16 and 70", ex.getMessage());
        }
    }

    @Nested
    @DisplayName("Req 1: 2-BVA on age (16 and 70)")
    class Req1BoundaryTests {

        @ParameterizedTest(name = "age {0} -> valid")
        @ValueSource(ints = {16, 70})
        @Tag("bva")
        void validBoundaries(int age) {
            assertEquals("Registration successful",
                    service.registerMember("Sara Ali", age));
        }

        @ParameterizedTest(name = "age {0} -> invalid")
        @ValueSource(ints = {15, 71})
        @Tag("bva")
        void invalidBoundaries(int age) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.registerMember("Sara Ali", age));
        }
    }

    // ===================== Requirement 2 =====================
    @Nested
    @DisplayName("Req 2: Email validation")
    class Req2EmailTests {

        @Test
        @Tag("equivalence")
        @DisplayName("EP1: valid new email")
        void validEmail() {
            assertEquals("Email is valid", service.validateEmail("sara@gym.com"));
        }

        @ParameterizedTest(name = "EP2-4: email without @ [{0}]")
        @NullSource
        @ValueSource(strings = {"", "saragym.com"})
        @Tag("equivalence")
        void emailWithoutAt(String email) {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.validateEmail(email));
            assertEquals("Email must contain @", ex.getMessage());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP5: duplicate email")
        void duplicateEmail() {
            repository.emails.add("sara@gym.com");
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.validateEmail("sara@gym.com"));
            assertEquals("Email already exists", ex.getMessage());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP6: domain without a dot")
        void domainWithoutDot() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.validateEmail("sara@gym"));
            assertEquals("Email format is invalid", ex.getMessage());
        }

        @ParameterizedTest(name = "BVA: email [{0}] -> invalid format")
        @ValueSource(strings = {"@", "@gym.com", "sara@", "sara@@gym.com", "sara @gym.com"})
        @Tag("bva")
        void invalidFormat(String email) {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.validateEmail(email));
            assertEquals("Email format is invalid", ex.getMessage());
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA: smallest valid email a@b.c")
        void smallestValidEmail() {
            assertEquals("Email is valid", service.validateEmail("a@b.c"));
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA: single character without @ is rejected")
        void singleCharNoAt() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.validateEmail("a"));
            assertEquals("Email must contain @", ex.getMessage());
        }
    }

    // ===================== Requirement 3 =====================
    @Nested
    @DisplayName("Req 3: Phone validation")
    class Req3PhoneTests {

        @Test
        @Tag("equivalence")
        @DisplayName("EP1: valid 10-digit phone")
        void validPhone() {
            assertEquals("Phone is valid", service.validatePhone("0791234567"));
        }

        @ParameterizedTest(name = "EP2-5: wrong length [{0}]")
        @NullSource
        @ValueSource(strings = {"", "12345", "12345678901"})
        @Tag("equivalence")
        void wrongLength(String phone) {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.validatePhone(phone));
            assertEquals("Phone must be exactly 10 digits", ex.getMessage());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP6: 10 characters but contains a letter")
        void containsLetter() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.validatePhone("07912345a7"));
            assertEquals("Phone must contain digits only", ex.getMessage());
        }

        @ParameterizedTest(name = "BVA: phone {0} -> {1}")
        @CsvSource({
                "123456789, Phone must be exactly 10 digits",
                "12345678901, Phone must be exactly 10 digits"
        })
        @Tag("bva")
        void lengthBoundariesInvalid(String phone, String expected) {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.validatePhone(phone));
            assertEquals(expected, ex.getMessage());
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA: exactly 10 digits is valid")
        void exactBoundaryValid() {
            assertEquals("Phone is valid", service.validatePhone("1234567890"));
        }
    }

    // ============ Registration with email and phone (Req 1, 2, 3 together) ============
    @Nested
    @DisplayName("Registration: phone required, email optional")
    class FullRegistrationTests {

        @Test
        @Tag("equivalence")
        @DisplayName("Valid name, age, email and phone")
        void validWithEmailAndPhone() {
            assertEquals("Registration successful",
                    service.registerMember("Sara Ali", 30, "sara@gym.com", "0791234567"));
            assertEquals(1, repository.members.size());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("Email is optional (null), phone is given")
        void withoutEmail() {
            assertEquals("Registration successful",
                    service.registerMember("Sara Ali", 30, null, "0791234567"));
            assertEquals(1, repository.members.size());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("Empty email is treated as missing")
        void emptyEmail() {
            assertEquals("Registration successful",
                    service.registerMember("Sara Ali", 30, "", "0791234567"));
            assertEquals(1, repository.members.size());
        }

        @ParameterizedTest(name = "Phone missing [{0}]")
        @NullSource
        @ValueSource(strings = {"", "   "})
        @Tag("equivalence")
        void missingPhone(String phone) {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.registerMember("Sara Ali", 30, "sara@gym.com", phone));
            assertEquals("Phone is required", ex.getMessage());
            assertEquals(0, repository.members.size());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("Invalid name is rejected")
        void invalidName() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.registerMember("", 30, "sara@gym.com", "0791234567"));
            assertEquals("Name is required", ex.getMessage());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("Email without @ is rejected")
        void invalidEmail() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.registerMember("Sara Ali", 30, "saragym.com", "0791234567"));
            assertEquals("Email must contain @", ex.getMessage());
            assertEquals(0, repository.members.size());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("Duplicate email is rejected")
        void duplicateEmail() {
            repository.emails.add("sara@gym.com");
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.registerMember("Sara Ali", 30, "sara@gym.com", "0791234567"));
            assertEquals("Email already exists", ex.getMessage());
            assertEquals(0, repository.members.size());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("Invalid phone is rejected")
        void invalidPhone() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.registerMember("Sara Ali", 30, "sara@gym.com", "123"));
            assertEquals("Phone must be exactly 10 digits", ex.getMessage());
            assertEquals(0, repository.members.size());
        }
    }
}