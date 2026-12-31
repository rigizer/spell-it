package com.urs.spellit.security.jwt;

import com.urs.spellit.member.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** REST 와 게임 소켓이 함께 쓰는 Access Token 검증 */
@Service
@RequiredArgsConstructor
public class AccessTokenService {

    private final TokenProvider tokenProvider;
    private final MemberRepository memberRepository;

    public record AuthenticatedMember(long memberId, String nickname, Instant expiresAt, Authentication authentication) {
    }

    /**
     * 서명, 만료 시각, 로그아웃과 탈퇴 여부를 모두 확인한다.
     *
     * @throws RuntimeException 서명은 맞지만 Access Token 이 아닌 경우 (Refresh Token 등)
     */
    public Optional<AuthenticatedMember> authenticate(String token) {
        if (!StringUtils.hasText(token) || !tokenProvider.validateToken(token)) {
            return Optional.empty();
        }
        Authentication authentication = tokenProvider.getAuthentication(token);
        String key = authentication.getName();
        long memberId = Long.parseLong(key);
        String sessionId = tokenProvider.getSessionId(token);
        // 로그아웃하면 저장된 Refresh Token 이 삭제되고, 다시 로그인하거나 비밀번호를 바꾸면 세션 id 가 달라진다
        return memberRepository.findLoginOfMember(memberId, key)
                .filter(login -> tokenProvider.isSigned(login.getRefreshToken())
                        && Objects.equals(sessionId, tokenProvider.getSessionId(login.getRefreshToken())))
                .map(login -> new AuthenticatedMember(memberId, login.getNickname(), tokenProvider.getExpiration(token), authentication));
    }
}
