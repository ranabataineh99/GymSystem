package service;

import java.util.Arrays;
import java.util.List;
import model.Member;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Req 19: Member Search by Name")
class MemberSearchServiceTest {

    private final MemberSearchService service = new MemberSearchService();
    private final List<Member> members = Arrays.asList(
            new Member("Sara Ahmad", 22),
            new Member("Omar", 30),
            null,
            new Member(null, 20),
            new Member("sara Ali", 26)
    );

    @Test
    @DisplayName("Null or blank query throws exception")
    void blankOrNullQuery() {
        assertThrows(IllegalArgumentException.class, () -> service.searchByName(members, null));
        assertThrows(IllegalArgumentException.class, () -> service.searchByName(members, "   "));
    }

    @Test
    @DisplayName("Null or empty member list returns empty list")
    void nullOrEmptyMembers() {
        assertTrue(service.searchByName(null, "Sara").isEmpty());
        assertTrue(service.searchByName(List.of(), "Sara").isEmpty());
    }

    @Test
    @DisplayName("Case-insensitive search matches all containing members")
    void caseInsensitiveSearch() {
        List<Member> result = service.searchByName(members, "sara");
        assertEquals(2, result.size());
    }

    @Test
    @DisplayName("No matching member returns empty list")
    void noMatchReturnsEmpty() {
        assertTrue(service.searchByName(members, "Zaid").isEmpty());
    }
}