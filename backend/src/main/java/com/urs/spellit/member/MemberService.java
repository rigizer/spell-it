package com.urs.spellit.member;

import com.urs.spellit.common.exception.ApiException;
import com.urs.spellit.common.util.SecurityUtil;
import com.urs.spellit.game.CardRepository;
import com.urs.spellit.game.DeckRepository;
import com.urs.spellit.game.GameService;
import com.urs.spellit.game.entity.CardEntity;
import com.urs.spellit.game.entity.DeckEntity;
import com.urs.spellit.game.entity.GameCharacterEntity;
import com.urs.spellit.member.model.dto.*;
import com.urs.spellit.member.model.entity.Friend;
import com.urs.spellit.member.model.entity.FriendWaitEntity;
import com.urs.spellit.member.model.entity.Member;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MemberService {
    /** 화면(User/index.tsx)에서 고를 수 있는 카드 수와 같다 */
    private static final int MAX_DECK_SIZE = 5;
    /** 닉네임 길이 제한에 맞는 7자리 (36진수) */
    private static final long MAX_WITHDRAWN_SUFFIX = 78_364_164_096L;

    private final GameService gameService;
    private final MemberRepository memberRepository;
    private final DeckRepository deckRepository;
    private final CardRepository cardRepository;
    private final FriendWaitRepository friendWaitRepository;
    private final FriendRepository friendRepository;

    /** 본인의 정보 */
    public MemberResponseDto findMyInfo(long memberId)
    {
        return findMemberInfo(memberId, MemberResponseDto::of);
    }

    /** 다른 회원에게 보여도 되는 정보 */
    public MemberResponseDto findPublicInfo(long memberId)
    {
        return findMemberInfo(memberId, MemberResponseDto::publicOf);
    }

    private MemberResponseDto findMemberInfo(long memberId, Function<Member, MemberResponseDto> toResponse)
    {
        MemberResponseDto member = memberRepository.findById(memberId).map(toResponse).orElseThrow(MemberService::notFound);
        member.setDeck(this.getUserDeck(memberId));
        return member;
    }

    public List<CardEntity> getUserDeck(Long memberId) {
        // 예전에는 5장이 넘게 저장될 수 있었다
        return deckRepository.findAllByMemberIdOrderById(memberId, Limit.of(MAX_DECK_SIZE)).stream()
                .map(DeckEntity::getCard).collect(Collectors.toList());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public GameCharacterEntity setMyCharacter(GameCharacterEntity gameCharacterEntity) {
        Long id = gameCharacterEntity.getId();
        GameCharacterEntity gameCharacter = id == null ? null : gameService.getCharacter(id); //캐릭터ID에 대응하는 개체 (ex. 곽춘배)
        if (gameCharacter == null) {
            throw ApiException.badRequest("INVALID_CHARACTER", "존재하지 않는 캐릭터입니다.");
        }
        memberRepository.findById(SecurityUtil.getCurrentMemberId()).orElseThrow().changeGameCharacter(gameCharacter);
        return gameCharacter; //곽춘배 반환
    }

    public MemberRecordResponseDto getRecord()
    {
        return MemberRecordResponseDto.of(memberRepository.findById(SecurityUtil.getCurrentMemberId()).orElseThrow());
    }

    /**
     * 게임 서버가 판정한 두 사람의 결과(win, lose, draw)를 함께 전적에 반영
     *
     * @param results 회원 id → 결과
     */
    // 기본 격리 수준(REPEATABLE READ)에서는 두 번째 회원을 잠그기 전에 접속 상태가 바뀌면
    // MariaDB 가 "Record has changed since last read" 오류를 낸다
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void recordResults(Map<Long, String> results)
    {
        // 다른 게임의 기록과 겹쳐도 교착되지 않게 항상 id 순서로 잠근다
        new TreeMap<>(results).forEach((memberId, result) ->
                memberRepository.findWithLockById(memberId).orElseThrow().changeRecord(result));
    }

    /**
     * 덱 전체를 바꾼다. 카드를 하나씩 고를 때마다 저장하므로 5장보다 적거나 비어 있을 수 있다.
     * 예전에 같은 카드가 여러 장 저장된 덱은 그대로 쓰지만, 새로 저장할 때는 한 장씩만 받는다. 모든 카드는 누구나 쓸 수 있다.
     */
    // 겹친 저장이 섞이지 않게 회원 행을 잠그고 한 트랜잭션으로 처리한다. 격리 수준은 recordResults 와 같은 이유
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<CardEntity> setUserDeck(List<CardIdDto> cards) {
        if (cards.size() > MAX_DECK_SIZE) {
            throw ApiException.badRequest("INVALID_DECK", "카드는 %d장까지 고를 수 있습니다.".formatted(MAX_DECK_SIZE));
        }
        List<CardEntity> deck = new ArrayList<>();
        for (CardIdDto card : cards) {
            deck.add(Optional.ofNullable(card).map(CardIdDto::id).flatMap(cardRepository::findById)
                    .orElseThrow(() -> ApiException.badRequest("INVALID_DECK", "존재하지 않는 카드입니다.")));
        }
        if (deck.stream().map(CardEntity::getId).distinct().count() < deck.size()) {
            throw ApiException.badRequest("INVALID_DECK", "같은 카드는 한 장만 넣을 수 있습니다.");
        }
        Member member = memberRepository.findWithLockById(SecurityUtil.getCurrentMemberId()).orElseThrow();
        deckRepository.deleteAllByMemberId(member.getId());
        DeckEntity.toDeck(deckRepository, member, deck);
        return deck;
    }

    //친구 요청을 하는 입장. 상대는 id 로 받고, id 가 없거나 0이면 닉네임으로 찾는다
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FriendWaitResponseDto addFriendWait(FriendWaitRequestDto friendWaitRequestDto) {
        // 버튼을 연달아 눌러도 요청이 두 번 저장되지 않게 내 회원 행을 잠근다
        Member me=memberRepository.findWithLockById(SecurityUtil.getCurrentMemberId()).orElseThrow(); //나
        Long friendId=findFriend(friendWaitRequestDto).getId(); //친구Id

        if(friendId.equals(me.getId()))
            throw ApiException.badRequest("SELF_FRIEND", "나에게는 친구 요청을 보낼 수 없습니다.");
        if(isFriend(me.getId(), friendId))
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_FRIEND", "이미 친구입니다.");
        if(hasRequestedFriend(me.getId(), friendId))
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_REQUESTED", "이미 친구 요청을 보낸 상대입니다.");
        if(hasRequestedFriend(friendId, me.getId()))
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_RECEIVED", "상대가 이미 친구 요청을 보냈습니다.\n친구 목록에서 수락해 주세요.");

        //친구 대기 and 친구 리스트에 내가 없음//

        FriendWaitEntity friendWaitEntity=FriendWaitEntity.toBuild(friendId, me); //나 대기 객체 생성 (상대방 화면에 띄울 것이므로, 주체가 받는 상대방. 나 => friendId, 상대방 => myID)
        friendWaitRepository.save(friendWaitEntity); //친구 대기 리스트 저장

        return FriendWaitResponseDto.toResponse(friendWaitEntity.getFriendId(),friendWaitEntity.getMyId()); //내 Id, 친구 ID 반환
    }

    private Member findFriend(FriendWaitRequestDto request) {
        Optional<Member> friend;
        if (request.getFriendId() != null && request.getFriendId() != 0) {
            friend = memberRepository.findById(request.getFriendId());
        } else if (request.getFriendNickname() == null || request.getFriendNickname().isBlank()) {
            throw ApiException.badRequest("INVALID_NICKNAME", "닉네임을 입력해 주세요.");
        } else {
            friend = memberRepository.findByNickname(request.getFriendNickname());
        }
        // 탈퇴한 회원은 없는 회원과 똑같이 알린다
        return friend.filter(member -> !Boolean.TRUE.equals(member.getIsDeleted())).orElseThrow(MemberService::notFound);
    }

    //친구 수락을 하는 입장 (전제: 나의 친구대기창에 상대가 있음)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<FriendResponseDto> addFriend(FriendRequestDto friendRequestDto)
    {
        Long myId=SecurityUtil.getCurrentMemberId(); // 1
        Long friendId=friendRequestDto.getFriendId(); // 2

        Member me=(memberRepository.findById(myId)).get();
        //Member friend=(memberRepository.findById(friendId)).get();

        //String myEmail=me.getEmail();
        //String friendEmail=friend.getEmail();

        List<Friend> myFriends=me.getFriends();
        //List<Friend> Friends=friend.getFriends();

        ///입력값이 나인지 확인///
        if(friendId.equals(myId))
            throw new RuntimeException(("나는 세상에서 제일 소중한 친구입니다:) "));

        ///이미 친구인지 확인///
        for(Friend myFriend : myFriends)
        {
            if(myFriend.getFriendId().equals(friendId))
                throw new RuntimeException("이미 친구입니다.");
        }

        ///내 친구 대기 리스트에서 상대 삭제///
        List<FriendWaitEntity> myFriendWaitList=friendWaitRepository.findAllByMyId(myId); //내 친구대기 리스트
        FriendWaitEntity friendWait=FriendWaitEntity.checkExistsInWaitList(myFriendWaitList,friendId); //내 친구대기 리스트에 상대가 존재하는지 확인

        if(friendWait!=null) //존재
        {
            friendWaitRepository.delete(friendWait); //내 친구 대기 리스트에서 상대를 삭제
        }
        else //존재X
            throw new RuntimeException("내 친구 대기 리스트에 상대가 존재하지 않습니다.");

        ///상대의 친구대기 리스트에 내가 있으면 나를 삭제///
        List<FriendWaitEntity> friendFriendWaitList=friendWaitRepository.findAllByMyId(friendId); //상대의 친구대기 리스트
        FriendWaitEntity meWait=FriendWaitEntity.checkExistsInWaitList(friendFriendWaitList,myId); //상대의 친구대기 리스트에 내가 존재하는지 확인
        if(meWait!=null) //존재
            friendWaitRepository.delete(meWait); //상대의 친구 대기 리스트에서 나를 삭제

        ///내 친구 리스트에 상대 추가///
        Member friend=friendWait.getMember();
        Friend addFriend=Friend.toBuild(myId,friend);
        //myFriends.add(addFriend);
        //me.setFriends(myFriends);
        friendRepository.save(addFriend);
        
        ///상대의 친구 리스트에 나 추가///
        Friend addMe=Friend.toBuild(friendId,me);
        //Friends.add(addMe);
        //friend.setFriends(Friends);
        friendRepository.save(addMe);

        return FriendResponseDto.responseRelation(addFriend,addMe);
    }

    public List<FriendInfoDto> getFriendList()
    {
        return friendRepository.findAllByMyId(SecurityUtil.getCurrentMemberId()).stream()
                .map(friend -> FriendInfoDto.of(friend.getMember())).toList();
    }

    /** 나에게 친구 요청을 보낸 사람들 */
    public List<FriendInfoDto> getFriendWaitList()
    {
        return friendWaitRepository.findAllByMyId(SecurityUtil.getCurrentMemberId()).stream()
                .map(wait -> FriendInfoDto.of(wait.getMember())).toList();
    }

    public boolean isFriend(long memberId, long otherId)
    {
        return friendRepository.existsByMyIdAndFriendId(otherId, memberId);
    }

    /** 내가 상대에게 친구 요청을 보내고 아직 답을 받지 못했는지 */
    public boolean hasRequestedFriend(long memberId, long otherId)
    {
        return friendWaitRepository.existsByMyIdAndFriendId(otherId, memberId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Boolean deleteFriend(Long friendId)
    {
        Long myId=SecurityUtil.getCurrentMemberId();
        List<Friend> myFriends=friendRepository.findAllByMemberId(myId);
        List<Friend> friendFriends=friendRepository.findAllByMemberId(friendId);

        if(myId.equals(friendId))
            throw new RuntimeException("나는 세상에서 제일 소중한 친구입니다:) ");

        Friend me=Friend.checkExistsInFriends(friendFriends,myId);
        Friend friend=Friend.checkExistsInFriends(myFriends,friendId);
        if(friend!=null) {
            friendRepository.delete(friend);
        }
        else
            throw new RuntimeException("내 친구목록에 없는 친구입니다.");

        if(me!=null) {
            friendRepository.delete(me);
        }
        else
            throw new RuntimeException("상대 친구목록에 내가 없습니다.");

        return true;
    }
    @Transactional
    public List<Long> playerOnline(long memberId) {
        memberRepository.updateOnline(memberId, true);
        return getFriendIds(memberId);
    }

    @Transactional
    public List<Long> playerOffline(long memberId) {
        memberRepository.updateOnline(memberId, false);
        return getFriendIds(memberId);
    }

    @Transactional
    public List<Long> playerPlayStart(long memberId) {
        memberRepository.updatePlaying(memberId, true);
        return getFriendIds(memberId);
    }

    @Transactional
    public List<Long> playerPlayEnd(long memberId) {
        memberRepository.updatePlaying(memberId, false);
        return getFriendIds(memberId);
    }

    private List<Long> getFriendIds(long memberId) {
        return friendRepository.findAllByMyId(memberId).stream().map(Friend::getFriendId).toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void updateMemberInfoById(MemberUpdateRequestDto murDto) {
        Member member = memberRepository.findById(SecurityUtil.getCurrentMemberId()).orElseThrow(MemberService::notFound);
        // 화면은 상태 메시지만 바꿔도 지금 닉네임을 함께 보낸다. 예전에 정한 닉네임은 규칙에 맞지 않아도 그대로 쓸 수 있다
        if (!member.getNickname().equals(murDto.getNickname())) {
            MemberRules.checkNickname(murDto.getNickname());
            if (memberRepository.existsByNicknameAndIdNot(murDto.getNickname(), member.getId())) throw duplicateNickname();
        }
        MemberRules.checkText(murDto.getProfileMsg());
        member.setNickname(murDto.getNickname());
        member.setProfileMsg(murDto.getProfileMsg());
        try {
            memberRepository.flush();
        } catch (DataIntegrityViolationException e) { // 같은 닉네임으로 동시에 바꿈
            throw duplicateNickname();
        }
    }

    /** 닉네임은 겹칠 수 없으므로 탈퇴한 회원마다 다른 값으로 바꿔, 쓰던 닉네임을 다른 사람이 쓸 수 있게 한다 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void withdraw(long memberId) {
        Member member = memberRepository.findWithLockById(memberId).orElseThrow();
        String nickname = MemberRules.WITHDRAWN_PREFIX + Long.toString(memberId, 36);
        // 이 규칙이 생기기 전에 누가 같은 닉네임을 정했으면 다른 값을 쓴다
        while (memberRepository.existsByNicknameAndIdNot(nickname, memberId)) {
            nickname = MemberRules.WITHDRAWN_PREFIX
                    + Long.toString(ThreadLocalRandom.current().nextLong(MAX_WITHDRAWN_SUFFIX), 36);
        }
        member.changeNickname(nickname);
        member.changeIsDeleted(true);
    }

    public static ApiException duplicateNickname() {
        return new ApiException(HttpStatus.CONFLICT, "DUPLICATE_NICKNAME", "이미 사용 중인 닉네임입니다.");
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "존재하지 않는 회원입니다.");
    }
}
