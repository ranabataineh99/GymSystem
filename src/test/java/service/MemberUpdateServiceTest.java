package service;

import model.Member;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Requirement #4: Member Update Tests")
class MemberUpdateServiceTest {

    private MemberUpdateService service;
    private Member member;

    @BeforeEach
    void setUp() {
        service = new MemberUpdateService();
        member = new Member("Sara Ali", 25);
    }

    @Test
    @Tag("EP")
    void updateValidMember() {
        Member updated = service.updateMember(member, "Sara Ahmad", 30);
        assertAll(
            () -> assertEquals("Sara Ahmad", updated.getName()),
            () -> assertEquals(30, updated.getAge())
        );
    }

    @Test
    @Tag("EP")
    void updateNullMemberThrows() {
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.updateMember(null, "Sara Ahmad", 30));
        assertEquals("Member not found", ex.getMessage());
    }

    @ParameterizedTest
    @Tag("EP")
    @ValueSource(strings = {"", "   "})
    void updateBlankNameThrows(String badName) {
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.updateMember(member, badName, 30));
        assertEquals("Name is required", ex.getMessage());
    }

    @Test
    @Tag("EP")
    void updateNullNameThrows() {
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.updateMember(member, null, 30));
        assertEquals("Name is required", ex.getMessage());
    }

    @ParameterizedTest
    @Tag("BVA")
    @ValueSource(ints = {10, 15, 71, 80})
    void updateInvalidAgeThrows(int badAge) {
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.updateMember(member, "Sara Ahmad", badAge));
        assertEquals("Age must be between 16 and 70", ex.getMessage());
    }

    @ParameterizedTest
    @Tag("BVA")
    @ValueSource(ints = {16, 70})
    void updateBoundaryValidAges(int validAge) {
        Member updated = service.updateMember(member, "Sara Ahmad", validAge);
        assertEquals(validAge, updated.getAge());
    }
}
