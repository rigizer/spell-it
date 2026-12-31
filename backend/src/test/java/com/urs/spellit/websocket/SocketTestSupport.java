package com.urs.spellit.websocket;

import com.urs.spellit.member.MemberRepository;
import com.urs.spellit.member.model.entity.Member;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;

/** 실제 서버와 MariaDB 를 띄우고 소켓으로 접속하는 테스트의 공통 기능 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {"socket.auth-timeout=2s", "socket.ping-interval=1s", "socket.idle-timeout=6s"})
abstract class SocketTestSupport {
	private static final AtomicLong SEQUENCE = new AtomicLong(System.currentTimeMillis() % 1_000_000_000);
	private static final HttpClient HTTP = HttpClient.newHttpClient();

	@LocalServerPort
	protected int port;
	@Autowired
	protected MemberRepository memberRepository;

	protected final List<GameClient> clients = new ArrayList<>();

	protected record Account(long id, String email, String token, String refreshToken) {
		String credentials() {
			return body("email", email, "password", "pw");
		}
	}

	@AfterEach
	void closeAll() {
		// 다음 테스트의 대기열에 남지 않게 한다
		clients.forEach(GameClient::abort);
		clients.forEach(c -> await(() -> !isOnline(c.id)));
	}

	protected GameClient open(long id) {
		GameClient client = new GameClient(port, id, null);
		clients.add(client);
		return client;
	}

	protected GameClient login() {
		return login(signup());
	}

	protected GameClient login(Account account) {
		GameClient client = open(account.id());
		client.token = account.token();
		client.auth(account.token());
		client.expect("authenticated");
		return client;
	}

	/** @return 선공, 후공 순서 */
	protected GameClient[] match(GameClient a, GameClient b) {
		a.send("matchStart", "");
		a.expect("entQueue");
		b.send("matchStart", "");
		JsonNode room = a.expect("connected").path("roomInfo");
		assertThat(b.expect("connected").path("roomInfo").path("roomId")).isEqualTo(room.path("roomId"));
		GameClient[] p = room.path("playerList").path(0).path("memberId").asLong() == a.id
				? new GameClient[]{a, b} : new GameClient[]{b, a};
		for (int i = 0; i < 2; i++) {
			p[i].roomId = room.path("roomId").asLong();
			p[i].deck = room.path("playerList").path(i).path("deck");
		}
		return p;
	}

	protected int startReady(GameClient[] p) {
		for (GameClient c : p) c.send("readyTurn", "");
		int cost = p[0].expect("toReady").path("cost").asInt();
		assertThat(p[1].expect("toReady").path("cost").asInt()).isEqualTo(cost);
		return cost;
	}

	/** 서로 카드를 한 장씩 고른다 */
	protected void attack(GameClient[] p) {
		p[0].send("attackTurn", Map.of("cards", List.of(cheapest(p[0]))));
		p[1].expect("otherReady");
		p[1].send("attackTurn", Map.of("cards", List.of(cheapest(p[1]))));
		assertThat(p[0].expect("toAttack").path("attackCards").valueStream().map(c -> c.path("isMine").asBoolean()))
				.containsExactly(true, false);
		assertThat(p[1].expect("toAttack").path("attackCards").valueStream().map(c -> c.path("isMine").asBoolean()))
				.containsExactly(false, true);
	}

	private JsonNode cheapest(GameClient client) {
		return client.deck.valueStream().min(Comparator.comparingInt(c -> c.path("cost").asInt())).orElseThrow();
	}

	protected void castAll(GameClient[] p) {
		for (int i = 0; i < 2; i++) {
			GameClient other = p[1 - i];
			p[i].send("spell", Map.of("damage", 0.5, "transcriptIdx", -1));
			assertThat(other.expect("otherSpell").path("damage").path("damage").asDouble()).isEqualTo(0.5);
			p[i].send("combo", "");
			other.expect("combo");
			p[i].send("comboEnd", "");
			other.expect("comboEnd");
		}
	}

	protected void playTurn(GameClient[] p, double hp0, double hp1) {
		startReady(p);
		playTurnFromReady(p, hp0, hp1);
	}

	protected void playTurnFromReady(GameClient[] p, double hp0, double hp1) {
		attack(p);
		castAll(p);
		p[0].send("defenseTurn", Map.of("combo", 0.25));
		p[1].send("defenseTurn", Map.of("combo", 0));
		assertThat(p[0].expect("toDefense").path("combo").asDouble()).isZero();
		assertThat(p[1].expect("toDefense").path("combo").asDouble()).isEqualTo(0.25);
		p[0].send("settleTurn", Map.of("defense", true));
		p[1].send("settleTurn", Map.of("defense", false));
		assertThat(p[0].expect("toSettle").path("defense").asBoolean()).isFalse();
		assertThat(p[1].expect("toSettle").path("defense").asBoolean()).isTrue();
		p[0].send("gameOver", Map.of("hp", hp0));
		p[1].send("gameOver", Map.of("hp", hp1));
	}

	protected Account signup() {
		String n = unique();
		String email = "t" + n + "@test";
		String body = body("email", email, "password", "pw", "nickname", "t" + n);
		long id = json(http("POST", "/auth/signup", null, body)).path("id").asLong();
		JsonNode token = json(http("POST", "/auth/login", null, body));
		return new Account(id, email, token.path("accessToken").asString(), token.path("refreshToken").asString());
	}

	protected static String unique() {
		return Long.toString(SEQUENCE.incrementAndGet());
	}

	/** 이름과 값을 번갈아 받아 JSON 으로 만든다 */
	protected static String body(String... fields) {
		Map<String, String> body = new HashMap<>();
		for (int i = 0; i < fields.length; i += 2) body.put(fields[i], fields[i + 1]);
		return GameClient.MAPPER.writeValueAsString(body);
	}

	/** 화면과 같은 순서로 친구가 된다 */
	protected void befriend(GameClient a, GameClient b) {
		json(http("POST", "/member/friend/ask", a.token, "{\"friendId\":" + b.id + "}"));
		json(http("POST", "/member/friend/accept", b.token, "{\"friendId\":" + a.id + "}"));
	}

	protected HttpResponse<String> http(String method, String path, String token, String body, String... headers) {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api" + path))
				.timeout(Duration.ofSeconds(30))
				.header("Content-Type", "application/json")
				.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
		if (headers.length > 0) request.headers(headers);
		if (token != null) request.header("Authorization", "Bearer " + token);
		return HTTP.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString()).join();
	}

	protected JsonNode json(HttpResponse<String> response) {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		return GameClient.MAPPER.readTree(response.body());
	}

	protected Member member(long id) {
		return memberRepository.findById(id).orElseThrow();
	}

	/** 이 회원의 전적이 한 게임도 없거나(null), 이 결과 한 번뿐인지 확인한다 */
	protected void assertOnlyResult(GameClient client, String result) {
		Member member = member(client.id);
		assertThat(List.of(member.getPlayCount(), member.getWinCount(), member.getLoseCount(), member.getDrawCount()))
				.as("판, 승, 패, 무")
				.isEqualTo(result == null ? List.of(0, 0, 0, 0) : result.equals("win") ? List.of(1, 1, 0, 0) : List.of(1, 0, 1, 0));
	}

	protected boolean isOnline(long id) {
		return memberRepository.findById(id).map(m -> Boolean.TRUE.equals(m.getIsOnline())).orElse(false);
	}

	protected void await(BooleanSupplier condition) {
		long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
		while (!condition.getAsBoolean()) {
			assertThat(deadline - System.nanoTime()).as("시간 초과").isPositive();
			try {
				Thread.sleep(20);
			} catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}
	}
}
