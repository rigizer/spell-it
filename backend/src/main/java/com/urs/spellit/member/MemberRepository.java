package com.urs.spellit.member;

import com.urs.spellit.member.model.entity.Member;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface MemberRepository extends JpaRepository<Member,Long> {
    Optional<Member> findByEmail(String email);
    boolean existsByEmail(String email);
    Optional<Member> findById(Long id);
    Optional<Member> findByNickname(String nickname);

    boolean existsByNickname(String nickname);
    boolean existsByNicknameAndIdNot(String nickname, Long id);

    interface LoginAccount {
        Long getId();
        String getPassword();
    }

    @Query("select m.id as id, m.password as password from member m where m.email = :email")
    Optional<LoginAccount> findAccountByEmail(@Param("email") String email);

    interface MemberLogin {
        String getNickname();
        String getRefreshToken();
    }

    /** 로그아웃(Refresh Token 삭제)하거나 탈퇴한 회원이면 비어 있다 */
    @Query("""
            select m.nickname as nickname, r.value as refreshToken from member m, RefreshToken r
            where m.id = :memberId
              and (m.isDeleted is null or m.isDeleted = false)
              and r.key = :tokenKey
            """)
    Optional<MemberLogin> findLoginOfMember(@Param("memberId") long memberId, @Param("tokenKey") String tokenKey);

    // 전적 저장과 접속 상태 변경이 겹쳐도 서로 덮어쓰거나 실패하지 않게 한다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Member> findWithLockById(long id);

    @Modifying
    @Transactional
    @Query("update member m set m.isOnline = :online where m.id = :memberId")
    void updateOnline(@Param("memberId") long memberId, @Param("online") boolean online);

    @Modifying
    @Transactional
    @Query("update member m set m.isPlaying = :playing where m.id = :memberId")
    void updatePlaying(@Param("memberId") long memberId, @Param("playing") boolean playing);

    @Modifying
    @Transactional
    @Query("update member m set m.isOnline = false, m.isPlaying = false where m.isOnline = true or m.isPlaying = true")
    void resetPresence();
}
