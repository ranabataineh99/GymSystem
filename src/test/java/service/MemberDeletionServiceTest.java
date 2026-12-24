package service;

import model.Member;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Req 5: Member Deletion")
class MemberDeletionServiceTest {

    private final MemberDeletionService service = new MemberDeletionService();

    @Test
    @DisplayName("Null member throws exception")
    void deleteNullMember() {
        assertThrows(IllegalArgumentException.class, () -> service.deleteMember(null, false));
    }

    @Test
    @DisplayName("Member with active subscription cannot be deleted")
    void deleteMemberWithActiveSubscription() {
        Member member = new Member("Sara", 22);
        assertThrows(IllegalStateException.class, () -> service.deleteMember(member, true));
    }

    @Test
    @DisplayName("Member without active subscription is deleted successfully")
    void deleteMemberWithoutActiveSubscription() {
        Member member = new Member("Sara", 22);
        String result = service.deleteMember(member, false);
        assertEquals("Member deleted: Sara", result);
    }
}