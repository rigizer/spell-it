package com.urs.spellit.member.model.dto;

import com.urs.spellit.game.entity.CardEntity;
import com.urs.spellit.game.entity.GameCharacterEntity;
import com.urs.spellit.member.model.entity.Member;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class MemberResponseDto {
    private Long id;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String email; // 본인에게만 보낸다
    private String nickname;
    private int level;
    private int exp;
    private int playCount;
    private int winCount;
    private int loseCount;
    private int drawCount;
    private String profileMsg;
    private GameCharacterEntity gameCharacter;
    private List<CardEntity> deck;
    private Boolean isOnline;
    private Boolean isPlaying;


    /** 본인에게 보낼 정보 */
    public static MemberResponseDto of(Member member) {
        MemberResponseDto response = publicOf(member);
        response.setEmail(member.getEmail());
        return response;
    }

    /** 다른 회원에게 보여도 되는 정보 */
    public static MemberResponseDto publicOf(Member member) {
        return MemberResponseDto.builder().id(member.getId())
                .nickname(member.getNickname())
                .level(member.getLevel())
                .exp(member.getExp())
                .playCount(member.getPlayCount())
                .winCount(member.getWinCount())
                .loseCount(member.getLoseCount())
                .drawCount(member.getDrawCount())
                .profileMsg(member.getProfileMsg())
                .gameCharacter(member.getGameCharacterEntity())
                .isOnline(member.getIsOnline())
                .isPlaying(member.getIsPlaying())
                .build();
    }


}
