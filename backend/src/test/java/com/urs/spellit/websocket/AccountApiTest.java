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

	/* ===== 토큰 ===== */

	@Test
	@DisplayName("다시 로그인해도 로그아웃하기 전의 토큰은 쓸 수 없다")
	void tokenStaysInvalidAfterRelogin() {
		Account account = signup();
		assertThat(json(http("POST", "/auth/logout", account.token(), "")).asInt()).isEqualTo(200);
		JsonNode relogin = json(http("POST", "/auth/login", null, account.credentials()));
		assertThat(info(relogin.path("accessToken").asString())).isEqualTo(200);
		assertThat(info(account.token())).isEqualTo(401);
		assertThat(reissue(account.token(), account.refreshToken()).statusCode()).isEqualTo(401);
	}

	@Test
	@DisplayName("비밀번호를 바꾸면 모든 기기의 이전 토큰을 못 쓰고, 바꾼 기기는 새 토큰으로 이어서 쓴다")
	void passwordChangeRevokesOldTokens() {
		Account account = signup();
		String otherDevice = json(http("POST", "/auth/login", null, account.credentials())).path("accessToken").asString();
		HttpResponse<String> changed = changePassword(account.token(), "pw", "새 비밀번호");
		assertThat(changed.statusCode()).isEqualTo(200);
		assertThat(info(account.token())).isEqualTo(401);
		assertThat(info(otherDevice)).isEqualTo(401);
		assertThat(reissue(account.token(), account.refreshToken()).statusCode()).isEqualTo(401);

		JsonNode tokens = json(changed);
		assertThat(info(tokens.path("accessToken").asString())).isEqualTo(200);
		JsonNode reissued = json(reissue(tokens.path("accessToken").asString(), tokens.path("refreshToken").asString()));
		assertThat(info(reissued.path("accessToken").asString())).isEqualTo(200);
		assertThat(http("POST", "/auth/login", null, account.credentials()).statusCode()).isEqualTo(401);
	}

	@Test
	@DisplayName("다른 기기에서 로그인하거나 재발급받아도 이미 쓰던 토큰은 만료될 때까지 쓸 수 있다")
	void anotherLoginKeepsFirstDevice() {
		Account account = signup();
		JsonNode second = json(http("POST", "/auth/login", null, account.credentials()));
		assertThat(info(account.token())).isEqualTo(200);
		JsonNode reissued = json(reissue(second.path("accessToken").asString(), second.path("refreshToken").asString()));
		for (String token : List.of(account.token(), second.path("accessToken").asString(), reissued.path("accessToken").asString())) {
			assertThat(info(token)).isEqualTo(200);
		}
		// 한 번 쓴 Refresh Token 은 다시 쓸 수 없다
		assertThat(reissue(second.path("accessToken").asString(), second.path("refreshToken").asString()).statusCode()).isEqualTo(401);
	}

	@Test
	@DisplayName("같은 순간에 발급한 Refresh Token 도 서로 다르다")
	void refreshTokensAreUnique() {
		Account account = signup();
		Set<String> tokens = new HashSet<>();
		for (int i = 0; i < 5; i++) {
			tokens.add(json(http("POST", "/auth/login", null, account.credentials())).path("refreshToken").asString());
		}
		assertThat(tokens).hasSize(5).allSatisfy(t -> assertThat(t.length()).isLessThanOrEqualTo(255)); // rt_value 길이
	}

	@Test
	@DisplayName("이전 버전이 발급한 토큰은 배포 뒤에도 쓸 수 있고, 로그아웃하면 끝난다")
	void legacyTokensKeepWorking() {
		Account account = signup();
		String access = legacyToken(account.id(), Duration.ofHours(1));
		String refresh = legacyToken(null, Duration.ofDays(1));
		refreshTokenRepository.saveValue(Long.toString(account.id()), refresh);
		assertThat(info(access)).isEqualTo(200);
		JsonNode reissued = json(reissue(access, refresh));
		assertThat(info(reissued.path("accessToken").asString())).isEqualTo(200);
		assertThat(info(access)).isEqualTo(200);
		json(http("POST", "/auth/logout", access, ""));
		json(http("POST", "/auth/login", null, account.credentials()));
		assertThat(info(access)).isEqualTo(401);
		assertThat(info(reissued.path("accessToken").asString())).isEqualTo(401);
	}

	@Test
	@DisplayName("만료된 Access Token 은 401 이고 Refresh Token 으로 다시 받을 수 있다")
	void expiredTokenCanBeReissued() {
		Account account = signup();
		String refresh = legacyToken(null, Duration.ofDays(1));
		refreshTokenRepository.saveValue(Long.toString(account.id()), refresh);
		String expired = legacyToken(account.id(), Duration.ofSeconds(-1));
		assertThat(info(expired)).isEqualTo(401);
		assertThat(info(json(reissue(expired, refresh)).path("accessToken").asString())).isEqualTo(200);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	@DisplayName("로그아웃하거나 비밀번호를 바꾸면 이전 토큰으로 연결된 소켓도 새 게임을 할 수 없다")
	void revokedSocketCannotStartMatch(boolean logout) {
		Account account = signup();
		GameClient client = login(account);
		if (logout) {
			json(http("POST", "/auth/logout", account.token(), ""));
			assertThat(client.closeCode()).isEqualTo(4401);
			return;
		}
		String token = json(changePassword(account.token(), "pw", "pw2")).path("accessToken").asString();
		client.expectNothing(); // 바꾼 기기의 연결은 유지된다
		client.auth(token);
		client.expect("authenticated");
		client.send("matchStart", "");
		client.expect("entQueue");
		json(changePassword(token, "pw2", "pw3"));
		client.send("matchStart", ""); // 새 토큰으로 인증하지 않음
		assertThat(client.closeCode()).isEqualTo(4401);
	}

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
