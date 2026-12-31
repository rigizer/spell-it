package com.urs.spellit.security.token;

import com.urs.spellit.common.exception.ApiException;
import com.urs.spellit.member.MemberRepository;
import com.urs.spellit.member.model.entity.Member;
import com.urs.spellit.security.jwt.TokenProvider;
import com.urs.spellit.security.token.dto.TokenDto;
import com.urs.spellit.security.token.entity.RefreshToken;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 토큰의 발급과 무효화. 모든 토큰에는 로그인 세션 id 가 들어 있고, 저장된 Refresh Token 과 세션이 같은 토큰만 유효하다.
 * 로그아웃하면 저장된 토큰이 없어지고 비밀번호를 바꾸면 세션이 바뀌어 이전 토큰을 모두 못 쓰게 된다.
 * 로그아웃하지 않고 다른 기기에서 로그인하면 같은 세션을 이어 쓰므로, 먼저 로그인한 기기의 Access Token 도 만료될 때까지 유효하다.
 */
// 같은 회원의 요청은 회원 행을 잠가 순서대로 처리한다.
// 기본 격리 수준(REPEATABLE READ)에서는 잠그기 전에 접속 상태 등이 바뀌면 MariaDB 가 오류를 낸다
@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
public class TokenSessionService {
    private final TokenProvider tokenProvider;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 로그인
     *
     * @param verifiedPassword 확인을 마친 비밀번호(암호화된 값). 확인하는 사이에 비밀번호가 바뀌었으면 거부한다
     */
    public TokenDto open(Authentication authentication, String verifiedPassword) {
        lockMember(authentication, verifiedPassword);
        String key = authentication.getName();
        Optional<String> stored = refreshTokenRepository.findByKey(key).map(RefreshToken::getValue);
        // 읽을 수 없는 토큰(서명 키가 바뀐 경우 등)이면 새 세션을 시작한다
        String sessionId = stored.filter(tokenProvider::isSigned).isPresent()
                ? tokenProvider.getSessionId(stored.get()) : tokenProvider.newId();
        return issue(authentication, sessionId);
    }

    /** 재발급. 한 번 쓴 Refresh Token 은 다시 쓸 수 없다 */
    public TokenDto renew(Authentication authentication, String refreshToken) {
        lockMember(authentication);
        String stored = refreshTokenRepository.findByKey(authentication.getName()).map(RefreshToken::getValue).orElse(null);
        if (stored == null || !stored.equals(refreshToken)) throw expired();
        return issue(authentication, tokenProvider.getSessionId(stored));
    }

    /** 비밀번호를 바꾸고, 바꾼 기기에만 새 토큰을 준다. verifiedPassword 는 open 과 같다 */
    public TokenDto changePassword(Authentication authentication, String verifiedPassword, String encodedPassword) {
        Member member = lockMember(authentication, verifiedPassword);
        member.setPassword(encodedPassword);
        eventPublisher.publishEvent(new TokensRevokedEvent(member.getId(), false));
        return issue(authentication, tokenProvider.newId());
    }

    /** 로그아웃 */
    public void close(long memberId) {
        memberRepository.findWithLockById(memberId).orElseThrow();
        refreshTokenRepository.deleteByKey(Long.toString(memberId));
        eventPublisher.publishEvent(new TokensRevokedEvent(memberId, true));
    }

    private TokenDto issue(Authentication authentication, String sessionId) {
        TokenDto token = tokenProvider.generateTokenDto(authentication, sessionId);
        refreshTokenRepository.saveValue(authentication.getName(), token.getRefreshToken());
        return token;
    }

    private Member lockMember(Authentication authentication, String verifiedPassword) {
        Member member = lockMember(authentication);
        if (!member.getPassword().equals(verifiedPassword)) throw expired();
        return member;
    }

    private Member lockMember(Authentication authentication) {
        return memberRepository.findWithLockById(Long.parseLong(authentication.getName()))
                .filter(member -> !Boolean.TRUE.equals(member.getIsDeleted()))
                .orElseThrow(TokenSessionService::expired);
    }

    public static ApiException expired() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "로그인이 만료되었습니다. 다시 로그인해 주세요.");
    }
}
