package com.urs.spellit.member;

import com.urs.spellit.common.util.SecurityUtil;
import com.urs.spellit.game.entity.CardEntity;
import com.urs.spellit.game.entity.GameCharacterEntity;
import com.urs.spellit.member.model.dto.*;
import com.urs.spellit.member.model.entity.Member;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/member")
@RequiredArgsConstructor
public class MemberController {
    private final MemberService memberService;
    private final MemberRepository memberRepository;

    @GetMapping("/info") //내 정보 요청
    public ResponseEntity<MemberResponseDto> findMemberInfoById()
    {
        return ResponseEntity.ok(memberService.findMyInfo(SecurityUtil.getCurrentMemberId()));
    }

    @GetMapping("/info/{userid}") //타 사용자 정보 요청
    public ResponseEntity<MemberResponseDto> findAnotherMemberInfoById(@PathVariable("userid") Long userId)
    {
        // 내 프로필 화면도 이 주소로 요청한다
        return ResponseEntity.ok(userId.equals(SecurityUtil.getCurrentMemberId())
                ? memberService.findMyInfo(userId) : memberService.findPublicInfo(userId));
    }

    @PutMapping("/info")
    public ResponseEntity<Object> updateMemberInfoById(@RequestBody MemberUpdateRequestDto murDto) {
        memberService.updateMemberInfoById(murDto);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/deck") //사용자 덱 정보 요청
    public ResponseEntity<List<CardEntity>> getUserDeck()
    {
        return ResponseEntity.ok(memberService.getUserDeck(SecurityUtil.getCurrentMemberId()));
    }

    @PostMapping("/deck") //사용자 덱 설정
    public ResponseEntity<List<CardEntity>> setUserDeck(@RequestBody List<CardEntity> cardEntities)
    {
        return ResponseEntity.ok(memberService.setUserDeck(cardEntities));
    }

    @PutMapping("/character") //캐릭터 선택
    public ResponseEntity<GameCharacterEntity> setMyCharacter(@RequestBody GameCharacterEntity gameCharacterEntity)
    {
        return ResponseEntity.ok(memberService.setMyCharacter(gameCharacterEntity));
    }

    // 전적은 게임이 끝날 때 서버가 기록한다. 클라이언트가 보낸 결과(playResult)는 쓰지 않고 현재 전적만 응답한다
    @PutMapping("/record")
    public ResponseEntity<MemberRecordResponseDto> getRecord()
    {
        return ResponseEntity.ok(memberService.getRecord());
    }

    @PostMapping("/friend/ask") //친구 신청
    public ResponseEntity<Long> addFriendWait(@RequestBody FriendWaitRequestDto friendWaitRequestDto)
    {
        if(friendWaitRequestDto.getFriendId() == null || friendWaitRequestDto.getFriendId() == 0) {
            Optional<Member> memberOpt = memberRepository.findByNickname(friendWaitRequestDto.getFriendNickname());
            if(memberOpt.isEmpty()) {
                return ResponseEntity.badRequest().body(0L);
            }
            friendWaitRequestDto.setFriendId(memberOpt.get().getId());
        }
        FriendWaitResponseDto resDto = memberService.addFriendWait(friendWaitRequestDto);
        return ResponseEntity.ok(resDto.getReceiveMemberId());
    }

    @PostMapping("/friend/accept") //친구 수락
    public ResponseEntity<List<FriendResponseDto>> addFriend(@RequestBody FriendRequestDto friendRequestDto)
    {
        return ResponseEntity.ok(memberService.addFriend(friendRequestDto));
    }

    @GetMapping("/friend/list") //내 친구 목록
    public ResponseEntity<List<FriendInfoDto>> getFriendList()
    {
        return ResponseEntity.ok(memberService.getFriendList());
    }

    @GetMapping("/friend/wait") //나에게 온 친구 요청 목록
    public ResponseEntity<List<FriendInfoDto>> getFriendWaitList()
    {
        return ResponseEntity.ok(memberService.getFriendWaitList());
    }

    @DeleteMapping("/friend/delete/{userId}") //친구삭제
    public ResponseEntity<Boolean> deleteFriend(@PathVariable("userId") Long friendId )
    {
        return ResponseEntity.ok(memberService.deleteFriend(friendId));
    }



    // 로그인2(목소리)
//    @PostMapping("/voicelogin")
//    public ResponseEntity<Member> voiceLoginCheck(@RequestBody MemberVoiceLoginCheckDto loginCheckDto){
//        return ResponseEntity.ok()
//
//    }
}
