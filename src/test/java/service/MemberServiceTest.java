package service;

import model.Member;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import repository.MemberRepository;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Members: Requirements 1 and 2")
class MemberServiceTest {

    // نسخة وهمية من الداتابيس: بتخزن بقائمة بدل داتابيس حقيقية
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

        @ParameterizedTest(name = "EP2-3: email without @ [{0}]")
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
        @DisplayName("EP4: duplicate email")
        void duplicateEmail() {
            repository.emails.add("sara@gym.com");
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.validateEmail("sara@gym.com"));
            assertEquals("Email already exists", ex.getMessage());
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

        @ParameterizedTest(name = "EP2-3: wrong length [{0}]")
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
        @DisplayName("EP4: 10 characters but contains a letter")
        void containsLetter() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.validatePhone("07912345a7"));
            assertEquals("Phone must contain digits only", ex.getMessage());
        }

        @ParameterizedTest(name = "BVA: length {0} -> {1}")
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
}