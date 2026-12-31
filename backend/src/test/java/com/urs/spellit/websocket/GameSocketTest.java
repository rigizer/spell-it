package com.urs.spellit.websocket;

import com.urs.spellit.member.model.entity.Member;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import tools.jackson.databind.JsonNode;

import java.net.http.WebSocketHandshakeException;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletionException;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class GameSocketTest extends SocketTestSupport {
	@Value("${secret.key}")
	private String secretKey;

	/* ===== 인증 ===== */

	@Test
	@DisplayName("유효한 토큰이면 토큰의 회원으로 인증한다")
	void authenticatesAsTokenOwner() {
		Account account = signup();
		GameClient client = open(account.id());
		client.auth(account.token());
		assertThat(client.expect("authenticated").path("memberId").asLong()).isEqualTo(account.id());
		await(() -> isOnline(account.id()));
	}

	@ParameterizedTest
	@ValueSource(strings = {"refresh", "expired", "forged", "loggedOut", "withdrawn", "empty"})
	@DisplayName("유효하지 않은 토큰은 4401 로 닫는다")
	void rejectsInvalidToken(String kind) {
		Account account = signup();
		String token = switch (kind) {
			case "refresh" -> account.refreshToken();
			case "expired" -> token(account, secretKey, Duration.ofSeconds(-1));
			case "forged" -> token(account, Base64.getEncoder().encodeToString(new byte[64]), Duration.ofHours(1));
			case "loggedOut" -> {
				json(http("POST", "/auth/logout", account.token(), ""));
				yield account.token();
			}
			case "withdrawn" -> {
				Member member = member(account.id());
				member.setIsDeleted(true);
				memberRepository.save(member);
				yield account.token();
			}
			default -> "";
		};
		GameClient client = open(account.id());
		client.auth(token);
		assertThat(client.closeCode()).isEqualTo(4401);
		assertThat(isOnline(account.id())).isFalse();
		// REST 도 같은 토큰을 거부한다
		assertThat(http("GET", "/healthcheck", token, null).statusCode()).isEqualTo(401);
	}

	@Test
	@DisplayName("인증하지 않고 보낸 메시지는 처리하지 않고 닫는다")
	void rejectsEventsBeforeAuth() {
		Account victim = signup();
		GameClient attacker = open(victim.id());
		attacker.send("login", "");
		assertThat(attacker.closeCode()).isEqualTo(4401);
		assertThat(isOnline(victim.id())).isFalse();
	}

	@Test
	@DisplayName("인증하지 않는 소켓은 제한 시간 뒤에 닫는다")
	void closesUnauthenticatedSocketAfterTimeout() {
		assertThat(open(0).closeCode()).isEqualTo(4408);
	}

	@Test
	@DisplayName("인증한 소켓은 핑 응답만으로 유지된다")
	void keepsQuietSocketAlive() throws Exception {
		GameClient client = login();
		Thread.sleep(8000); // idle-timeout 보다 길게
		client.expectNothing();
	}

	@Test
	@DisplayName("인증한 뒤에는 다른 회원으로 바꿀 수 없다")
	void cannotSwitchMember() {
		GameClient client = login();
		client.auth(signup().token());
		assertThat(client.closeCode()).isEqualTo(4401);
	}

	@Test
	@DisplayName("다른 회원의 memberId 로 보낸 메시지는 거부한다")
	void rejectsImpersonation() {
		GameClient victim = login();
		GameClient attacker = login();
		attacker.send("matchStart", victim.id, "");
		attacker.expect("error");
		attacker.send("matchRequest", victim.id, Map.of("otherId", victim.id));
		attacker.expect("error");
		victim.expectNothing();
		// 대기열에 피해자가 들어가지 않았다
		victim.send("matchStart", "");
		victim.expect("entQueue");
	}

	@Test
	@DisplayName("만료된 토큰으로도 하던 게임은 끝내지만 새 게임은 할 수 없다")
	void tokenExpiryDoesNotCutMatch() throws Exception {
		Account account = signup();
		GameClient a = open(account.id());
		a.auth(token(account, secretKey, Duration.ofSeconds(3)));
		a.expect("authenticated");
		GameClient[] p = match(a, login());
		Thread.sleep(3500);
		playTurn(p, 500, 0);
		p[0].expect("gameOver");
		p[1].expect("gameOver");
		a.send("matchStart", "");
		assertThat(a.closeCode()).isEqualTo(4401);
	}

	/* ===== Origin ===== */

	@Test
	@DisplayName("다른 사이트의 Origin 은 거부하고 같은 호스트는 허용한다")
	void checksOrigin() {
		Throwable thrown = catchThrowable(() -> new GameClient(port, 0, "https://evil.example"));
		assertThat(thrown).isInstanceOf(CompletionException.class);
		assertThat(thrown.getCause()).isInstanceOf(WebSocketHandshakeException.class);
		assertThat(((WebSocketHandshakeException) thrown.getCause()).getResponse().statusCode()).isEqualTo(403);
		clients.add(new GameClient(port, 0, "https://localhost"));
	}

	/* ===== 입력 검증 ===== */

	@Test
	@DisplayName("잘못된 메시지를 받아도 방과 소켓이 유지된다")
	void survivesMalformedMessages() {
		GameClient[] p = match(login(), login());
		for (String message : List.of("", "{", "[]", "null", "\"x\"", "{}", "{\"event\":null}", "{\"event\":{}}",
				"{\"event\":\"없는이벤트\"}", "[".repeat(5000), "{\"event\":\"spell\",\"roomId\":\"x\",\"memberId\":[]}",
				"{\"event\":\"loading\",\"roomId\":1e99}")) {
			p[0].raw(message);
			p[0].expect("error");
		}
		startReady(p);
		for (Object data : Arrays.asList(null, "", Map.of(), Map.of("cards", "x"), Map.of("cards", List.of()),
				Map.of("cards", Arrays.asList(null, 1, "x", Map.of(), Map.of("id", "x"), Map.of("id", 999999))))) {
			p[0].send("attackTurn", data);
			p[0].expect("error");
		}
		attack(p);
		castAll(p);
		p[0].send("defenseTurn", Map.of("combo", 99));
		p[1].send("defenseTurn", "");
		assertThat(p[0].expect("toDefense").path("combo").asDouble()).isEqualTo(0);
		assertThat(p[1].expect("toDefense").path("combo").asDouble()).isEqualTo(1);
		p[0].send("settleTurn", null);
		p[1].send("settleTurn", Map.of("defense", true));
		assertThat(p[0].expect("toSettle").path("defense").asBoolean()).isTrue();
		assertThat(p[1].expect("toSettle").path("defense").asBoolean()).isFalse();
		p[0].send("gameOver", Map.of("hp", "x"));
		p[0].expect("error");
		p[0].send("gameOver", Map.of("hp", 100));
		p[1].send("gameOver", Map.of("hp", 200));
		for (GameClient c : p) c.expect("toReady");
	}

	@Test
	@DisplayName("긴 카드 목록은 받고 제한을 넘는 메시지는 닫는다")
	void limitsMessageSize() {
		GameClient client = login();
		client.send("test", "가".repeat(12_000));
		client.expect("test");
		client.send("test", "a".repeat(SocketRoomHandler.MAX_MESSAGE_SIZE + 1));
		assertThat(client.closeCode()).isEqualTo(1009);
	}

	@Test
	@DisplayName("카드의 위력과 코스트는 서버 값을 쓴다")
	void usesServerCardValues() {
		GameClient[] p = match(login(), login());
		int cost = startReady(p);
		JsonNode card = p[0].deck.path(0);
		Map<String, Object> tampered = Map.of("id", card.path("id").asLong(), "damage", 99999, "cost", 0, "spell", "아");
		p[0].send("attackTurn", Map.of("cards", Collections.nCopies(10, tampered)));
		p[1].expect("otherReady");
		p[1].send("attackTurn", Map.of("cards", List.of(p[1].deck.path(2))));
		JsonNode cards = p[0].expect("toAttack").path("attackCards");
		p[1].expect("toAttack");
		assertThat(cards.path(0).path("card")).isEqualTo(card);
		long mine = cards.valueStream().filter(c -> c.path("isMine").asBoolean()).count();
		assertThat(mine).isPositive().isEqualTo(cost / card.path("cost").asInt());
	}

	/* ===== 방과 순서 ===== */

	@Test
	@DisplayName("참여하지 않은 방에는 아무것도 할 수 없다")
	void outsiderCannotTouchRoom() {
		GameClient[] p = match(login(), login());
		GameClient outsider = login();
		outsider.roomId = p[0].roomId;
		for (String event : List.of("loading", "readyTurn", "attackTurn", "spell", "combo", "comboEnd", "spellEnd",
				"defenseTurn", "settleTurn", "gameOver")) {
			outsider.send(event, Map.of("hp", 0));
			outsider.expect("error");
			outsider.send(event, p[0].id, Map.of("hp", 0)); // memberId 사칭
			outsider.expect("error");
		}
		outsider.send("leaveMatch", "");
		outsider.expectNothing();
		for (GameClient c : p) c.expectNothing();
	}

	@Test
	@DisplayName("내 순번과 단계가 아니면 거부한다")
	void rejectsOutOfTurnEvents() {
		GameClient[] p = match(login(), login());
		p[0].send("gameOver", Map.of("hp", 500));
		p[0].expect("error");
		startReady(p);
		attack(p);
		p[1].send("spell", Map.of("damage", 1, "transcriptIdx", -1)); // 선공 차례
		p[1].expect("error");
		p[1].send("spellEnd", "");
		p[1].expect("error");
		p[0].expectNothing();
	}

	@Test
	@DisplayName("정확도는 카드마다 한 번 0과 1 사이로 전달된다")
	void relaysOneClampedScorePerCard() {
		GameClient[] p = match(login(), login());
		startReady(p);
		attack(p);
		p[0].send("spell", Map.of("damage", -1, "transcriptIdx", 3));
		JsonNode info = p[1].expect("otherSpell").path("damage");
		assertThat(info.path("damage").asInt()).isEqualTo(-1);
		assertThat(info.path("transcriptIdx").asInt()).isEqualTo(3);
		p[0].send("spell", Map.of("damage", 50, "transcriptIdx", -1));
		assertThat(p[1].expect("otherSpell").path("damage").path("damage").asDouble()).isEqualTo(1);
		p[0].send("spell", Map.of("damage", 1, "transcriptIdx", -1));
		p[0].send("comboEnd", "");
		p[1].expect("comboEnd");
		// 정확도를 보내지 않고 넘기면 0 으로 채운다
		p[1].send("comboEnd", "");
		assertThat(p[0].expect("otherSpell").path("damage").path("damage").asDouble()).isZero();
		p[0].expect("comboEnd");
	}

	/* ===== 정상 게임 ===== */

	@Test
	@DisplayName("게임을 끝까지 하고 다시 매칭한다")
	void playsFullMatchAndRematch() {
		GameClient a = login();
		GameClient b = login();
		GameClient[] p = match(a, b);
		await(() -> Boolean.TRUE.equals(member(a.id).getIsPlaying()) && Boolean.TRUE.equals(member(b.id).getIsPlaying()));
		playTurn(p, 300, 200);
		for (GameClient c : p) c.expect("toReady");
		playTurnFromReady(p, 120, 0);
		assertThat(p[0].expect("gameOver").path("result").asString()).isEqualTo("win");
		assertThat(p[1].expect("gameOver").path("result").asString()).isEqualTo("lose");
		// 전적은 서버가 이미 기록했고, 클라이언트가 보낸 결과로는 바뀌지 않는다
		for (int i = 0; i < 2; i++) {
			JsonNode record = json(http("PUT", "/member/record", p[1].token, "{\"playResult\":\"win\"}"));
			assertThat(record.path("winCount").asInt()).isZero();
			assertThat(record.path("loseCount").asInt()).isEqualTo(1);
			assertThat(record.path("playCount").asInt()).isEqualTo(1);
			assertThat(record.path("exp").asInt()).isEqualTo(300);
		}
		assertThat(member(p[0].id).getWinCount()).isEqualTo(1);
		await(() -> !member(a.id).getIsPlaying() && !member(b.id).getIsPlaying());

		// 다시 매칭한 뒤에도 정상 종료된 게임에서는 otherDrop 이 오지 않는다
		long previousRoomId = p[0].roomId;
		p = match(p[1], p[0]);
		assertThat(p[0].roomId).isNotEqualTo(previousRoomId);
		playTurn(p, 0, 0);
		for (GameClient c : p) assertThat(c.expect("gameOver").path("result").asString()).isEqualTo("draw");
		p[0].close();
		await(() -> !isOnline(a.id) || !isOnline(b.id));
		p[1].expectNothing();
	}

	@Test
	@DisplayName("체력은 늘어날 수 없다")
	void hpCannotIncrease() {
		GameClient[] p = match(login(), login());
		playTurn(p, 100, 50);
		for (GameClient c : p) c.expect("toReady");
		playTurnFromReady(p, 90, 0);
		assertThat(p[1].expect("gameOver").path("result").asString()).isEqualTo("lose");
		p[0].expect("gameOver");

		p = match(p[0], p[1]);
		playTurn(p, 100, 0.4); // 소수점 아래는 버린다
		p[0].expect("gameOver");
		assertThat(p[1].expect("gameOver").path("result").asString()).isEqualTo("lose");
	}

	/* ===== 이탈 ===== */

	@ParameterizedTest
	@CsvSource({"0,abort", "1,abort", "2,abort", "3,abort", "4,abort", "1,close", "2,logout", "3,leaveMatch", "0,matchRequest"})
	@DisplayName("어느 단계에서 나가도 상대에게 알리고 방을 정리한다")
	void notifiesOpponentWhenLeavingAtAnyPhase(int phase, String how) {
		GameClient[] p = match(login(), login());
		if (phase >= 1) startReady(p);
		if (phase >= 2) attack(p);
		if (phase >= 3) {
			castAll(p);
			for (GameClient c : p) c.send("defenseTurn", Map.of("combo", 0));
			for (GameClient c : p) c.expect("toDefense");
		}
		if (phase >= 4) {
			for (GameClient c : p) c.send("settleTurn", Map.of("defense", false));
			for (GameClient c : p) c.expect("toSettle");
			p[0].send("gameOver", Map.of("hp", 500)); // 남은 쪽만 결과를 보낸 상태
			p[0].expectNothing();
		}
		switch (how) {
			case "abort" -> p[1].abort();
			case "close" -> p[1].close();
			default -> p[1].send(how, Map.of());
		}
		JsonNode info = p[0].expect("otherDrop");
		assertThat(info.path("roomId").asLong()).isEqualTo(p[0].roomId);
		boolean stays = how.equals("leaveMatch") || how.equals("matchRequest");
		assertThat(info.path("reason").asString()).isEqualTo(stays ? "left" : "disconnected");
		if (how.equals("logout")) assertThat(p[1].closeCode()).isEqualTo(1000);
		await(() -> !member(p[0].id).getIsPlaying() && !member(p[1].id).getIsPlaying());
		await(() -> isOnline(p[1].id) == stays);
		// 게임이 시작된 뒤에 나가면 나간 쪽이 패배한다. 알림을 받았을 때는 이미 기록되어 있다
		assertThat(info.has("result")).isTrue();
		assertThat(info.path("result").asString("없음")).isEqualTo(phase >= 1 ? "win" : "없음");
		assertOnlyResult(p[0], phase >= 1 ? "win" : null);
		assertOnlyResult(p[1], phase >= 1 ? "lose" : null);
		// 남은 사람은 바로 다시 매칭할 수 있다
		match(p[0], login());
	}

	@Test
	@DisplayName("대기열에서 나간 사람과는 매칭되지 않는다")
	void doesNotMatchWithGhosts() {
		GameClient aborted = login();
		aborted.send("matchStart", "");
		aborted.expect("entQueue");
		aborted.abort();
		await(() -> !isOnline(aborted.id));
		GameClient left = login();
		left.send("matchStart", "");
		left.expect("entQueue");
		left.send("leaveMatch", "");
		left.expectNothing();
		GameClient waiting = login();
		waiting.send("matchStart", "");
		waiting.expect("entQueue");
		waiting.send("matchStart", ""); // 두 번 눌러도 자신과 매칭되지 않는다
		waiting.expect("entQueue");
		GameClient other = login();
		other.send("matchStart", "");
		waiting.expect("connected");
		other.expect("connected");
	}

	@Test
	@DisplayName("같은 회원이 다시 접속하면 이전 소켓을 4409 로 닫고 상대에게 알린다")
	void newConnectionReplacesOldOne() {
		Account account = signup();
		GameClient first = login(account);
		GameClient other = login();
		match(first, other);
		GameClient second = login(account);
		assertThat(first.closeCode()).isEqualTo(4409);
		other.expect("otherDrop");
		// 이전 소켓이 닫혀도 새 소켓은 그대로 접속 중이다
		second.expectNothing();
		assertThat(isOnline(account.id())).isTrue();
		match(second, other);
	}

	/* ===== 친구 ===== */

	@Test
	@DisplayName("친구 대전은 초대받은 사람만 수락할 수 있다")
	void onlyInviteeCanAccept() {
		GameClient inviter = login();
		GameClient invitee = login();
		GameClient outsider = login();
		befriend(inviter, invitee);
		inviter.send("matchRequest", Map.of("otherId", invitee.id));
		JsonNode request = invitee.expect("matchRequest");
		assertThat(request.path("friend").path("memberId").asLong()).isEqualTo(inviter.id);
		long roomId = request.path("roomId").asLong();

		outsider.roomId = roomId;
		outsider.send("matchResponse", Map.of("otherId", inviter.id, "response", true));
		assertThat(outsider.expect("otherDrop").path("reason").asString()).isEqualTo("unavailable");
		outsider.send("matchResponse", Map.of("otherId", inviter.id, "response", false));
		outsider.expectNothing();
		inviter.expectNothing();

		invitee.roomId = roomId;
		invitee.send("matchResponse", Map.of("otherId", inviter.id, "response", true));
		inviter.expect("connected");
		assertThat(invitee.expect("connected").path("roomInfo").path("roomId").asLong()).isEqualTo(roomId);
	}

	@Test
	@DisplayName("친구 대전이 이루어질 수 없으면 신청한 사람에게 알린다")
	void tellsInviterWhenMatchIsImpossible() {
		GameClient inviter = login();
		GameClient invitee = login();
		befriend(inviter, invitee);
		inviter.send("matchRequest", Map.of("otherId", 0)); // 접속 중이 아님
		inviter.expect("matchRefuse");
		inviter.send("matchRequest", Map.of("otherId", invitee.id));
		invitee.expect("matchRequest");
		invitee.send("matchResponse", Map.of("otherId", inviter.id, "response", false));
		inviter.expect("matchRefuse");
		inviter.send("matchRequest", Map.of("otherId", invitee.id));
		invitee.expect("matchRequest");
		invitee.abort();
		inviter.expect("matchRefuse");
	}

	@Test
	@DisplayName("친구에게 접속과 게임 상태를 알린다")
	void notifiesFriendsOfPresence() {
		Account a = signup();
		Account b = signup();
		json(http("POST", "/member/friend/ask", a.token(), "{\"friendId\":" + b.id() + "}"));
		json(http("POST", "/member/friend/accept", b.token(), "{\"friendId\":" + a.id() + "}"));
		GameClient me = login(a);
		await(() -> isOnline(a.id()));
		GameClient friend = login(b);
		assertThat(me.expect("friendLogin").path("friendId").asLong()).isEqualTo(b.id());
		GameClient[] p = match(friend, login());
		assertThat(me.expect("playStart").path("friendId").asLong()).isEqualTo(b.id());
		p[0].abort();
		p[1].abort();
		assertThat(me.expect("playEnd").path("friendId").asLong()).isEqualTo(b.id());
		assertThat(me.expect("friendLogout").path("friendId").asLong()).isEqualTo(b.id());
	}

	/* ===== 동시성 ===== */

	@Test
	@DisplayName("동시에 매칭해도 모두 서로 다른 두 명씩 묶인다")
	void matchesConcurrentPlayersInPairs() {
		List<GameClient> players = IntStream.range(0, 20).mapToObj(i -> login()).toList();
		players.parallelStream().forEach(c -> c.send("matchStart", ""));
		Map<Long, Set<Long>> rooms = new HashMap<>();
		for (GameClient c : players) {
			c.roomId = c.expectRoomAfterQueue().path("roomId").asLong();
			rooms.computeIfAbsent(c.roomId, id -> new HashSet<>()).add(c.id);
		}
		assertThat(rooms).hasSize(10).allSatisfy((id, members) -> assertThat(members).hasSize(2));
		players.parallelStream().forEach(c -> c.send("readyTurn", ""));
		players.forEach(c -> c.expect("toReady"));
	}

	/** 로그인해서 받은 토큰과 만료 시각이나 서명 키만 다른 토큰 */
	private String token(Account account, String key, Duration validity) {
		var claims = Jwts.parser().verifyWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secretKey))).build()
				.parseSignedClaims(account.token()).getPayload();
		return Jwts.builder().claims(claims).expiration(Date.from(Instant.now().plus(validity)))
				.signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(key)), Jwts.SIG.HS512).compact();
	}
}
