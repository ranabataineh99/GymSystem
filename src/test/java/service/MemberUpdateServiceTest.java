package service;

import model.Member;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class MemberUpdateServiceTest {

    private final MemberUpdateService service = new MemberUpdateService();

    @Test
    void testUpdateMemberValid() {
        Member original = new Member("Leen", 20, "leen@mail.com", "0790000000");
        Member updated = service.updateMember(original, "  Sara  ", 25);

        assertEquals("Sara", updated.getName());
        assertEquals(25, updated.getAge());
        assertEquals("leen@mail.com", updated.getEmail());
        assertEquals("0790000000", updated.getPhone());
    }

    @Test
    void testUpdateMemberBoundaryAges() {
        Member original = new Member("Ali", 20);
        assertEquals(16, service.updateMember(original, "Ali", 16).getAge());
        assertEquals(70, service.updateMember(original, "Ali", 70).getAge());
    }

    @Test
    void testUpdateMemberNullMemberThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> service.updateMember(null, "Ali", 20));
    }

    @Test
    void testUpdateMemberNullNameThrows() {
        Member original = new Member("Ali", 20);
        assertThrows(IllegalArgumentException.class,
                () -> service.updateMember(original, null, 20));
    }

    @Test
    void testUpdateMemberBlankNameThrows() {
        Member original = new Member("Ali", 20);
        assertThrows(IllegalArgumentException.class,
                () -> service.updateMember(original, "   ", 20));
    }

    @Test
    void testUpdateMemberAgeTooLowThrows() {
        Member original = new Member("Ali", 20);
        assertThrows(IllegalArgumentException.class,
                () -> service.updateMember(original, "Ali", 15));
    }

    @Test
    void testUpdateMemberAgeTooHighThrows() {
        Member original = new Member("Ali", 20);
        assertThrows(IllegalArgumentException.class,
                () -> service.updateMember(original, "Ali", 71));
    }

    @Test
    void testUpdateMemberWithEmailAndPhone() {
        Member original = new Member("Leen", 21, "old@mail.com", "0790000000");
        Member updated = service.updateMember(original, "  Leen Nafa  ", 22, "  new@mail.com  ", "  0791111111  ");

        assertEquals("Leen Nafa", updated.getName());
        assertEquals(22, updated.getAge());
        assertEquals("new@mail.com", updated.getEmail());
        assertEquals("0791111111", updated.getPhone());
    }

    @Test
    void testUpdateMemberWithNullEmailAndPhoneKeepsOriginal() {
        Member original = new Member("Leen", 21, "old@mail.com", "0790000000");
        Member updated = service.updateMember(original, "Leen", 22, null, null);

        assertEquals("old@mail.com", updated.getEmail());
        assertEquals("0790000000", updated.getPhone());
    }

    @Test
    void testUpdateMemberWithBlankEmailAndPhoneKeepsOriginal() {
        Member original = new Member("Leen", 21, "old@mail.com", "0790000000");
        Member updated = service.updateMember(original, "Leen", 22, "   ", "   ");

        assertEquals("old@mail.com", updated.getEmail());
        assertEquals("0790000000", updated.getPhone());
    }
}