package com.urs.spellit.game;

import com.urs.spellit.game.entity.DeckEntity;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface DeckRepository extends JpaRepository<DeckEntity, Long> {
    long countByMember_Id(Long id);
    List<DeckEntity> findAllByMemberIdOrderById(Long memberId, Limit limit);
    @Transactional
    @Modifying
    @Query("delete from deck d where d.member.id = :memberId")
    void deleteAllByMemberId(Long memberId);
}
