package com.urs.spellit.member;

import com.urs.spellit.member.model.entity.Member;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MemberRepository extends JpaRepository<Member,Long> {
    Optional<Member> findByEmail(String email);
    boolean existsByEmail(String email);
    Optional<Member> findById(Long id);
    Optional<Member> findByNickname(String nickname);

    boolean existsByNickname(String nickname);

    /** 로그아웃(Refresh Token 삭제)하거나 탈퇴한 회원이면 비어 있다 */
    @Query("""
            select m.nickname from member m
            where m.id = :memberId
              and (m.isDeleted is null or m.isDeleted = false)
              and exists (select 1 from RefreshToken r where r.key = :tokenKey)
            """)
    Optional<String> findNicknameOfLoggedInMember(@Param("memberId") long memberId, @Param("tokenKey") String tokenKey);
}
