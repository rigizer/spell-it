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

	/* ===== 탈퇴 ===== */

	@Test
	@DisplayName("여러 명이 탈퇴할 수 있고, 탈퇴한 회원은 로그인할 수 없다")
	void manyMembersCanWithdraw() {
		Set<String> nicknames = new HashSet<>();
		for (int i = 0; i < 3; i++) {
			Account account = signup();
			assertThat(json(http("POST", "/auth/withdrawal", account.token(), "")).asInt()).isEqualTo(200);
			assertThat(info(account.token())).isEqualTo(401);
			assertThat(reissue(account.token(), account.refreshToken()).statusCode()).isEqualTo(401);
			assertThat(http("POST", "/auth/login", null, account.credentials()).statusCode()).isEqualTo(401);
			Member member = member(account.id());
			assertThat(member.getIsDeleted()).isTrue();
			assertThat(member.getNickname().length()).isLessThanOrEqualTo(10);
			nicknames.add(member.getNickname());
		}
		assertThat(nicknames).hasSize(3).doesNotContain("null");
	}

	@Test
	@DisplayName("다른 회원이 탈퇴한 회원의 닉네임을 먼저 쓰고 있어도 탈퇴할 수 있다")
	void withdrawsEvenIfNicknameIsTaken() {
		Account account = signup();
		Member squatter = member(signup().id()); // 규칙이 생기기 전에 정한 닉네임
		squatter.setNickname("탈퇴＃" + Long.toString(account.id(), 36).toUpperCase());
		memberRepository.save(squatter);
		json(http("POST", "/auth/withdrawal", account.token(), ""));
		assertThat(member(account.id()).getNickname()).startsWith("탈퇴#");
	}

	@ParameterizedTest
	@ValueSource(strings = {"탈퇴#1a", " 탈퇴#1a", "탈퇴＃zz", "null", "NULL"})
	@DisplayName("탈퇴한 회원에게 쓰는 닉네임은 쓸 수 없다")
	void withdrawnNicknameIsReserved(String nickname) {
		assertThat(signup("r" + unique() + "@test", "pw", nickname).statusCode()).isEqualTo(400);
		Account account = signup();
		assertThat(updateInfo(account, nickname, "").statusCode()).isEqualTo(400);
		assertThat(json(http("POST", "/auth/signup/nickname", null, body("nickname", nickname))).asBoolean()).isFalse();
	}

	/* ===== 가입과 정보 변경 ===== */

	static Stream<List<String>> invalidSignups() {
		return Stream.of(
				Arrays.asList("", "pw", "a1"), Arrays.asList(null, "pw", "a2"), List.of("notmail", "pw", "a3"),
				List.of("a b@test", "pw", "a4"), List.of("a".repeat(40) + "@test", "pw", "a5"),
				List.of("p1@test", "", "a6"), Arrays.asList("p2@test", null, "a7"),
				List.of("p3@test", "a".repeat(73), "a8"), List.of("p4@test", "가".repeat(25), "a9"),
				List.of("n1@test", "pw", ""), List.of("n2@test", "pw", "  "), Arrays.asList("n3@test", "pw", null),
				List.of("n4@test", "pw", "가".repeat(11)), List.of("n5@test", "pw", "a\nb"),
				List.of("n6@test", "pw", "\u3164\u3164"), List.of("n7@test", "pw", "\u200b\u2800"));
	}

	@ParameterizedTest
	@MethodSource("invalidSignups")
	@DisplayName("잘못된 정보로는 가입할 수 없고 이유를 알려준다")
	void rejectsInvalidSignup(List<String> values) {
		HttpResponse<String> response = signup(values.get(0), values.get(1), values.get(2));
		assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
		assertThat(GameClient.MAPPER.readTree(response.body()).path("message").asString("")).isNotBlank();
	}

	@Test
	@DisplayName("깨진 문자가 든 닉네임과 상태 메시지는 받지 않는다")
	void rejectsBrokenText() {
		String n = unique();
		assertThat(http("POST", "/auth/signup", null, "{\"email\":\"" + n + "@test\",\"password\":\"pw\",\"nickname\":\"a\\ud800\"}").statusCode()).isEqualTo(400);
		Account account = signup();
		assertThat(http("PUT", "/member/info", account.token(),
				"{\"nickname\":\"" + member(account.id()).getNickname() + "\",\"profileMsg\":\"\\ud800\"}").statusCode()).isEqualTo(400);
	}

	@Test
	@DisplayName("프론트엔드와 DB 가 허용하는 가장 긴 값으로 가입할 수 있다")
	void acceptsLongestValues() {
		String n = unique();
		String email = "a".repeat(35 - n.length()) + n + "@test";
		String password = "가".repeat(24); // 72바이트
		String nickname = "가".repeat(10 - 4) + n.substring(n.length() - 4);
		assertThat(json(http("POST", "/auth/signup/email", null, body("email", email))).asBoolean()).isTrue();
		assertThat(json(http("POST", "/auth/signup/nickname", null, body("nickname", nickname))).asBoolean()).isTrue();
		json(signup(email, password, nickname));
		json(http("POST", "/auth/login", null, body("email", email, "password", password)));
		// 중복
		assertThat(json(http("POST", "/auth/signup/email", null, body("email", email))).asBoolean()).isFalse();
		assertThat(signup(email, password, "x" + n.substring(1)).statusCode()).isEqualTo(409);
		assertThat(signup("b" + n + "@test", password, nickname).statusCode()).isEqualTo(409);
		assertThat(json(http("POST", "/auth/signup/email", null, body("email", "x".repeat(41)))).asBoolean()).isFalse();
	}

	@Test
	@DisplayName("내 정보를 잘못된 값이나 남의 닉네임으로 바꿀 수 없다")
	void validatesProfileUpdate() {
		Account account = signup();
		String nickname = member(account.id()).getNickname();
		assertThat(updateInfo(account, "", "").statusCode()).isEqualTo(400);
		assertThat(updateInfo(account, "a".repeat(11), "").statusCode()).isEqualTo(400);
		assertThat(updateInfo(account, nickname, "가".repeat(256)).statusCode()).isEqualTo(400);
		assertThat(updateInfo(account, member(signup().id()).getNickname(), "").statusCode()).isEqualTo(409);
		assertThat(updateInfo(account, nickname, "가".repeat(255)).statusCode()).isEqualTo(200);
		assertThat(member(account.id()).getProfileMsg()).hasSize(255);
		assertThat(http("PUT", "/member/character", account.token(), "{\"id\":999}").statusCode()).isEqualTo(400);
		assertThat(http("PUT", "/member/character", account.token(), "{}").statusCode()).isEqualTo(400);
		assertThat(http("PUT", "/member/character", account.token(), "{\"id\":2}").statusCode()).isEqualTo(200);
		assertThat(member(account.id()).getGameCharacterEntity().getId()).isEqualTo(2);
	}

	/* ===== 비밀번호 ===== */

	@Test
	@DisplayName("새 비밀번호가 너무 길면 현재 비밀번호가 틀린 것과 구분되는 이유를 알려준다")
	void distinguishesPasswordErrors() {
		Account account = signup();
		assertThat(code(changePassword(account.token(), "pw", "a".repeat(73)))).isEqualTo("INVALID_PASSWORD");
		assertThat(code(changePassword(account.token(), "pw", ""))).isEqualTo("INVALID_PASSWORD");
		assertThat(code(changePassword(account.token(), "틀림", "pw2"))).isEqualTo("WRONG_PASSWORD");
		assertThat(changePassword(account.token(), "pw", "a".repeat(72)).statusCode()).isEqualTo(200);
	}

	@Test
	@DisplayName("예전에 72바이트보다 긴 비밀번호로 가입한 회원도 로그인하고 비밀번호를 바꿀 수 있다")
	void longLegacyPasswordStillWorks() {
		String password = "긴비밀번호".repeat(8); // 120바이트. 예전 버전은 앞 72바이트만 저장했다
		Account account = signup();
		Member member = member(account.id());
		member.setPassword(new BCryptPasswordEncoder().encode(password.substring(0, 24)));
		memberRepository.save(member);
		JsonNode token = json(http("POST", "/auth/login", null, body("email", member.getEmail(), "password", password)));
		assertThat(changePassword(token.path("accessToken").asString(), password, "pw2").statusCode()).isEqualTo(200);
	}

	/* ===== 로그인 시도 제한 ===== */

	@Test
	@DisplayName("비밀번호를 여러 번 틀리면 그 계정과 주소의 로그인만 잠시 제한한다")
	void throttlesFailedLogins() {
		Account victim = signup();
		Account other = signup();
		int limited = 0;
		for (int i = 0; i < 15; i++) {
			// 앞에 붙인 가짜 주소를 바꿔도 피할 수 없다
			if (loginFrom("198.51.100." + i + ", 203.0.113.9, 172.18.0.5", victim, "wrong" + i) == 429) limited++;
		}
		assertThat(limited).isBetween(3, 6);
		assertThat(loginFrom("203.0.113.9, 172.18.0.5", victim, "pw")).isEqualTo(429);
		assertThat(loginFrom("203.0.113.9, 172.18.0.5", other, "pw")).isEqualTo(200);
		assertThat(loginFrom("203.0.113.77, 172.18.0.5", victim, "pw")).isEqualTo(200);
	}

	@Test
	@DisplayName("맞는 비밀번호로는 여러 번 로그인해도 제한하지 않는다")
	void doesNotThrottleSuccessfulLogins() {
		Account account = signup();
		for (int i = 0; i < 25; i++) assertThat(loginFrom("203.0.113.9", account, "pw")).isEqualTo(200);
	}

	@Test
	@DisplayName("이메일이나 비밀번호가 없으면 로그인할 수 없다")
	void rejectsIncompleteLogin() {
		for (String body : List.of("{}", "{\"email\":\"a@test\"}", "{\"password\":\"pw\"}", body("email", "a".repeat(5000), "password", "pw"))) {
			assertThat(http("POST", "/auth/login", null, body).statusCode()).as(body).isEqualTo(401);
		}
	}

	/* ===== 공개 범위 ===== */

	@Test
	@DisplayName("다른 회원의 이메일과 내부 정보는 알 수 없다")
	void hidesPrivateFields() {
		Account a = signup();
		Account b = signup();
		String email = member(b.id()).getEmail();
		assertThat(json(http("GET", "/member/info/" + b.id(), b.token(), null)).path("email").asString()).isEqualTo(email);
		assertThat(json(http("GET", "/member/info", b.token(), null)).path("email").asString()).isEqualTo(email);

		JsonNode info = json(http("GET", "/member/info/" + b.id(), a.token(), null));
		assertThat(info.toString()).doesNotContain(email);
		assertThat(info.propertyNames()).contains("id", "nickname", "level", "deck", "gameCharacter", "profileMsg", "playCount");
		assertThat(http("GET", "/member/info/999999999", a.token(), null).statusCode()).isEqualTo(404);

		json(http("POST", "/member/friend/ask", b.token(), "{\"friendId\":" + a.id() + "}"));
		assertThat(http("POST", "/member/friend/ask", b.token(), "{\"friendId\":999999999}").statusCode()).isEqualTo(404);
		JsonNode wait = json(http("GET", "/member/friend/wait", a.token(), null));
		json(http("POST", "/member/friend/accept", a.token(), "{\"friendId\":" + b.id() + "}"));
		JsonNode friends = json(http("GET", "/member/friend/list", a.token(), null));
		for (JsonNode list : List.of(wait, friends)) {
			assertThat(list).hasSize(1);
			assertThat(list.path(0).propertyNames()).containsExactlyInAnyOrder("id", "nickname", "level", "exp", "playCount",
					"winCount", "loseCount", "drawCount", "profileMsg", "gameCharacterEntity", "isOnline", "isPlaying");
			assertThat(list.path(0).path("gameCharacterEntity").path("englishName").asString()).isEqualTo("CB");
		}
	}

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
