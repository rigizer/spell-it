package com.urs.spellit.websocket;

import com.urs.spellit.member.model.entity.Member;
import com.urs.spellit.security.token.RefreshTokenRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** 회원 가입, 로그인, 토큰, 회원 정보 공개 범위 */
class AccountApiTest extends SocketTestSupport {
	@Value("${secret.key}")
	private String secretKey;
	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	/* ===== 공개 범위 ===== */

	@ParameterizedTest
	@CsvSource({"GET,/member/info", "GET,/member/info/1", "PUT,/member/info", "GET,/member/deck", "POST,/member/deck", "PUT,/member/character",
			"PUT,/member/record", "POST,/member/friend/ask", "POST,/member/friend/accept", "GET,/member/friend/list",
			"GET,/member/friend/wait", "DELETE,/member/friend/delete/1", "PUT,/auth/changepwd", "POST,/auth/logout"})
	@DisplayName("로그인하지 않으면 401 이다")
	void anonymousIsUnauthorized(String method, String path) {
		String body = path.equals("/member/deck") ? "[]" : "{\"password\":\"a\",\"passwordConfirm\":\"a\"}";
		assertThat(http(method, path, null, body).statusCode()).isEqualTo(401);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/swagger-ui/index.html", "/swagger-ui.html", "/v3/api-docs", "/v3/api-docs/swagger-config", "/resources/images?path=."})
	@DisplayName("API 문서와 서버의 임시 파일은 공개하지 않는다")
	void hidesDocsAndFiles(String path) {
		assertThat(http("GET", path, null, null).statusCode()).isIn(401, 404);
		HttpResponse<String> response = http("GET", path, signup().token(), null);
		assertThat(response.statusCode()).isEqualTo(404);
		assertThat(response.body()).contains("\"error\":\"Not Found\""); // 컨트롤러가 없다
	}

	/* ===== 공통 ===== */

	private int info(String token) {
		return http("GET", "/member/info", token, null).statusCode();
	}

	private HttpResponse<String> reissue(String access, String refresh) {
		return http("POST", "/auth/reissue", null, body("accessToken", access, "refreshToken", refresh));
	}

	private HttpResponse<String> changePassword(String token, String current, String password) {
		return http("PUT", "/auth/changepwd", token,
				body("originPassword", current, "password", password, "passwordConfirm", password));
	}

	private HttpResponse<String> signup(String email, String password, String nickname) {
		return http("POST", "/auth/signup", null, body("email", email, "password", password, "nickname", nickname));
	}

	private HttpResponse<String> updateInfo(Account account, String nickname, String profileMsg) {
		return http("PUT", "/member/info", account.token(), body("nickname", nickname, "profileMsg", profileMsg));
	}

	private int loginFrom(String forwardedFor, Account account, String password) {
		return http("POST", "/auth/login", null, body("email", account.email(), "password", password),
				"X-Forwarded-For", forwardedFor, "X-Real-IP", "172.18.0.5").statusCode();
	}

	private String code(HttpResponse<String> response) {
		assertThat(response.statusCode()).isEqualTo(400);
		return GameClient.MAPPER.readTree(response.body()).path("code").asString("");
	}

	/** 이전 버전과 같은 형식의 토큰. 회원이 없으면 Refresh Token */
	private String legacyToken(Long memberId, Duration validity) {
		var builder = Jwts.builder().expiration(Date.from(Instant.now().plus(validity)));
		if (memberId != null) builder.subject(memberId.toString()).claim("auth", "ROLE_USER");
		return builder.signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secretKey)), Jwts.SIG.HS512).compact();
	}
}
