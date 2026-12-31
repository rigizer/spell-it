package com.urs.spellit.security.token;

import com.urs.spellit.security.token.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, String> {
    Optional<RefreshToken> findByKey(String key);

    @Transactional
    @Modifying
    @Query("delete from RefreshToken r where r.key = :key")
    void deleteByKey(String key);

    // 같은 계정으로 동시에 로그인해도 충돌하지 않도록 조회 없이 한 문장으로 저장한다
    @Transactional
    @Modifying
    @Query(value = "INSERT INTO refresh_token (rt_key, rt_value) VALUES (:key, :value) " +
            "ON DUPLICATE KEY UPDATE rt_value = :value", nativeQuery = true)
    void saveValue(String key, String value);
}
