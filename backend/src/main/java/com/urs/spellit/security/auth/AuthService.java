package com.urs.spellit.security.auth;

import com.urs.spellit.common.exception.ApiException;
import com.urs.spellit.common.util.SecurityUtil;
import com.urs.spellit.game.CardRepository;
import com.urs.spellit.game.DeckRepository;
import com.urs.spellit.game.GameService;
import com.urs.spellit.game.entity.CardEntity;
import com.urs.spellit.game.entity.DeckEntity;
import com.urs.spellit.member.MemberRepository;
import com.urs.spellit.member.MemberRepository.LoginAccount;
import com.urs.spellit.member.MemberRules;
import com.urs.spellit.member.MemberService;
import com.urs.spellit.member.model.dto.*;
import com.urs.spellit.member.model.entity.Member;
import com.urs.spellit.security.jwt.TokenProvider;
import com.urs.spellit.security.token.TokenSessionService;
import com.urs.spellit.security.token.dto.TokenDto;
import com.urs.spellit.security.token.dto.TokenRequestDto;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final AuthenticationManager authenticationManager;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenProvider tokenProvider;
    private final TokenSessionService tokenSessionService;
    private final LoginLimiter loginLimiter;
    private final MemberService memberService;
    private final GameService gameService;
    private final CardRepository cardRepository;
    private final DeckRepository deckRepository;

    @Transactional
    public MemberResponseDto signup(MemberRequestDto memberRequestDto) {
        MemberRules.checkEmail(memberRequestDto.getEmail());
        MemberRules.checkNewPassword(memberRequestDto.getPassword());
        MemberRules.checkNickname(memberRequestDto.getNickname());
        MemberRules.checkText(memberRequestDto.getStartSpell());
        if (memberRepository.existsByEmail(memberRequestDto.getEmail())) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_EMAIL", "이미 가입한 이메일입니다.");
        }
        if (memberRepository.existsByNickname(memberRequestDto.getNickname())) {
            throw MemberService.duplicateNickname();
        }

        Member member = memberRequestDto.toMember(passwordEncoder);
        member.setLevel(1);
        member.setProfileMsg("상태메시지를 설정해주세요.");
        member.setGameCharacterEntity(gameService.getCharacter(1L));

        List<CardEntity> defaultCards=new ArrayList<>();
        defaultCards.add(cardRepository.findByCode("wind1"));
        defaultCards.add(cardRepository.findByCode("water1"));
        defaultCards.add(cardRepository.findByCode("fire1"));
        defaultCards.add(cardRepository.findByCode("earth1"));
        defaultCards.add(cardRepository.findByCode("light1"));
        member.setUserDeck(DeckEntity.toDeck(deckRepository,member,defaultCards));

        try {
            return MemberResponseDto.of(memberRepository.saveAndFlush(member));
        } catch (DataIntegrityViolationException e) { // 같은 값으로 동시에 가입함
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_MEMBER", "이미 사용 중인 이메일이나 닉네임입니다.");
        }
    }

    @Transactional
    public Boolean checkEmailDuplicate(MemberRequestDto memberRequestDto)
    {
        return MemberRules.isValidEmail(memberRequestDto.getEmail()) && !memberRepository.existsByEmail(memberRequestDto.getEmail());
    }

    @Transactional
    public Boolean checkNickNameDuplicate(MemberRequestDto memberRequestDto)
    {
        return MemberRules.isValidNickname(memberRequestDto.getNickname()) && !memberRepository.existsByNickname(memberRequestDto.getNickname());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int withdrawal() {
        // 요청 본문이 아닌 로그인한 사용자를 기준으로 처리
        long memberId = SecurityUtil.getCurrentMemberId();
        tokenSessionService.close(memberId);
        memberService.withdraw(memberId);
        return 200;
    }

    // 비밀번호를 확인하는 동안 DB 연결을 잡지 않도록 트랜잭션으로 묶지 않는다
    public TokenDto login(MemberRequestDto memberRequestDto, String clientIp) {
        String email = memberRequestDto.getEmail();
        String password = memberRequestDto.getPassword();
        if (email == null || email.length() > 255 || password == null) {
            throw new BadCredentialsException("이메일이나 비밀번호가 없습니다.");
        }
        // 1. 시도 횟수 제한. DB 는 대소문자 등이 달라도 같은 이메일로 보므로 회원 id 로 센다
        Optional<LoginAccount> found = memberRepository.findAccountByEmail(email);
        String account = found.map(a -> a.getId().toString()).orElse(email);
        loginLimiter.tryAcquire(account, clientIp);

        // 2. 실제로 검증 (사용자 비밀번호 체크) 이 이루어지는 부분
        //    authenticate 메서드가 실행이 될 때 CustomUserDetailsService 에서 만들었던 loadUserByUsername 메서드가 실행됨
        Authentication authentication = authenticationManager.authenticate(memberRequestDto.toAuthentication());
        loginLimiter.succeeded(account, clientIp);

        // 3. 인증 정보를 기반으로 JWT 토큰을 만들고 RefreshToken 저장
        return tokenSessionService.open(authentication, found.map(LoginAccount::getPassword).orElse(null));
    }

    public int logout()
    {
        // 요청 본문이 아닌 로그인한 사용자를 기준으로 처리
        tokenSessionService.close(SecurityUtil.getCurrentMemberId());
        return 200;
    }

    public TokenDto reissue(TokenRequestDto tokenRequestDto) {
        // 1. Refresh Token 검증
        if (!tokenProvider.validateToken(tokenRequestDto.getRefreshToken())) {
            throw TokenSessionService.expired();
        }

        // 2. Access Token 에서 Member ID 가져오기 (만료된 토큰도 가능)
        Authentication authentication;
        try {
            authentication = tokenProvider.getAuthentication(tokenRequestDto.getAccessToken());
        } catch (RuntimeException e) { // 서명이 다르거나 Access Token 이 아님
            throw TokenSessionService.expired();
        }

        // 3. 저장된 Refresh Token 과 일치하면 새 토큰 발급
        return tokenSessionService.renew(authentication, tokenRequestDto.getRefreshToken());
    }

    /** 비밀번호 변경. 이전 토큰은 모두 못 쓰게 되므로 새 토큰을 돌려준다 */
    public TokenDto changePassword(UserPasswordUpdateRequestDto changePwd, String clientIp) {
        MemberRules.checkNewPassword(changePwd.getPassword());
        if (!changePwd.getPassword().equals(changePwd.getPasswordConfirm())) {
            throw ApiException.badRequest("PASSWORD_MISMATCH", "새 비밀번호가 서로 다릅니다.");
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String account = authentication.getName();
        Member member = memberRepository.findById(Long.parseLong(account)).orElseThrow();
        loginLimiter.tryAcquire(account, clientIp);
        String origin = changePwd.getOriginPassword();
        if (origin == null || !passwordEncoder.matches(origin, member.getPassword())) {
            throw ApiException.badRequest("WRONG_PASSWORD", "현재 비밀번호를 확인해 주세요.");
        }
        loginLimiter.succeeded(account, clientIp);
        return tokenSessionService.changePassword(authentication, member.getPassword(), passwordEncoder.encode(changePwd.getPassword()));
    }
}
