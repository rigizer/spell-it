package com.urs.spellit.security.token;

/**
 * 회원이 가진 토큰이 모두 무효가 되었다.
 *
 * @param loggedOut 로그아웃이나 탈퇴면 true, 비밀번호를 바꿔 새 토큰을 받은 경우면 false
 */
public record TokensRevokedEvent(long memberId, boolean loggedOut) {
}
