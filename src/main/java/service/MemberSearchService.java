package service;

import java.util.ArrayList;
import java.util.List;
import model.Member;

public class MemberSearchService {

    public List<Member> searchByName(List<Member> members, String query) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Search query must not be blank");
        }
        List<Member> results = new ArrayList<>();
        if (members == null || members.isEmpty()) {
            return results;
        }
        String normalizedQuery = query.toLowerCase();
        for (Member member : members) {
            if (member != null && member.getName() != null
                    && member.getName().toLowerCase().contains(normalizedQuery)) {
                results.add(member);
            }
        }
        return results;
    }
}