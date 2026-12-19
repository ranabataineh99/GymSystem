package repository;

import model.Member;

public interface MemberRepository {
    void save(Member member);

    boolean existsByEmail(String email);
}