package com.urs.spellit.member.model.dto;

import com.urs.spellit.game.entity.GameCharacterEntity;
import com.urs.spellit.member.model.entity.Member;

/** 친구 목록과 친구 요청 목록에 보여주는 정보. 이메일 등 개인 정보는 담지 않는다 */
public record FriendInfoDto(Long id, String nickname, int level, int exp, int playCount, int winCount, int loseCount,
                            int drawCount, String profileMsg, GameCharacterEntity gameCharacterEntity,
                            Boolean isOnline, Boolean isPlaying) {

    public static FriendInfoDto of(Member member) {
        return new FriendInfoDto(member.getId(), member.getNickname(), member.getLevel(), member.getExp(),
                member.getPlayCount(), member.getWinCount(), member.getLoseCount(), member.getDrawCount(),
                member.getProfileMsg(), member.getGameCharacterEntity(), member.getIsOnline(), member.getIsPlaying());
    }
}
