package com.urs.spellit.websocket;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;

import static org.assertj.core.api.Assertions.assertThat;

/** 비정상적인 클라이언트가 상대에게 피해를 주지 못하는지 확인한다 */
class AbuseTest extends SocketTestSupport {

	@ParameterizedTest
	@ValueSource(strings = {"spell", "combo", "voiceSignal", "test"})
	@DisplayName("메시지를 끝없이 보내면 보낸 쪽이 끊기고 진다")
	void flooderIsClosedNotTheVictim(String event) {
		GameClient[] p = match(login(), login());
		startReady(p);
		attack(p);
		p[1].freeze(); // 받는 쪽의 네트워크가 잠시 느린 상황
		try {
			for (int i = 0; i < 40_000; i++) p[0].send(event, Map.of("damage", -1, "transcriptIdx", i, "pad", "x".repeat(300)));
		} catch (CompletionException e) {
			// 서버가 이미 끊었다
		}
		await(() -> member(p[0].id).getPlayCount() > 0);
		assertOnlyResult(p[0], "lose");
		assertOnlyResult(p[1], "win");
		assertThat(isOnline(p[1].id)).isTrue();
	}

	@Test
	@DisplayName("음성 인식이 가장 긴 주문을 한꺼번에 여러 번 보내도 제한에 걸리지 않는다")
	void allowsBurstsOfRealPlay() {
		GameClient[] p = match(login(), login());
		startReady(p);
		attack(p);
		// 가장 긴 주문이 55자이고 글자마다 한 번 보낸다
		for (int i = 0; i < 55 * 4; i++) p[0].send("spell", Map.of("damage", -1, "transcriptIdx", i % 55));
		for (int i = 0; i < 55 * 4; i++) {
			assertThat(p[1].expect("otherSpell").path("damage").path("transcriptIdx").asInt()).isEqualTo(i % 55);
		}
		p[0].send("spell", Map.of("damage", 1, "transcriptIdx", -1));
		assertThat(p[1].expect("otherSpell").path("damage").path("damage").asDouble()).isEqualTo(1);
	}

	@Test
	@DisplayName("깨진 문자가 든 메시지는 상대에게 전달하지 않는다")
	void brokenTextDoesNotCloseTheVictim() {
		GameClient[] p = match(login(), login());
		for (String data : List.of("\"\\ud800\"", "{\"\\udc00\":1}", "{\"sdp\":[\"a\\ud83d\"]}")) {
			p[0].raw("{\"event\":\"voiceSignal\",\"roomId\":" + p[0].roomId + ",\"data\":" + data + "}");
			p[0].expect("error");
		}
		p[0].send("voiceSignal", "정상 😀");
		assertThat(p[1].expect("voiceSignal").asString()).isEqualTo("정상 😀");
		// 자신에게 돌아오는 메시지로도 끊기지 않는다
		p[0].raw("{\"event\":\"test\",\"data\":\"\\ud800\"}");
		p[0].expect("test");
		startReady(p);
	}

	@Test
	@DisplayName("같은 단계에서 되풀이한 이벤트는 상대에게 한 번만 알린다")
	void relaysStageEventsOnce() {
		GameClient[] p = match(login(), login());
		startReady(p);
		Map<String, Object> cards = Map.of("cards", List.of(p[0].deck.path(0)));
		for (int i = 0; i < 5; i++) p[0].send("attackTurn", cards);
		p[1].expect("otherReady");
		p[0].expectNothing();
		p[1].expectNothing();
		p[1].send("attackTurn", Map.of("cards", List.of(p[1].deck.path(0))));
		p[0].expect("toAttack");
		p[1].expect("toAttack");
		for (int i = 0; i < 5; i++) p[0].send("combo", "");
		p[1].expect("combo");
		p[0].send("comboEnd", "");
		assertThat(p[1].expect("otherSpell").path("damage").path("damage").asDouble()).isZero();
		p[1].expect("comboEnd");
		p[1].send("combo", ""); // 다음 카드에서는 다시 알린다
		p[0].expect("combo");
	}

	@Test
	@DisplayName("친구 요청과 수락 알림은 실제로 요청하거나 수락한 상대에게만 간다")
	void socketFriendEventsNeedRelationship() {
		Account stranger = signup();
		Account target = signup();
		GameClient a = login(stranger);
		GameClient b = login(target);
		for (String event : List.of("friendRequest", "friendResponse")) a.send(event, Map.of("otherId", b.id));
		a.expectNothing();
		b.expectNothing();

		// 화면과 같은 순서: 저장한 뒤에 알린다. 모르는 사이에도 요청할 수 있다
		json(http("POST", "/member/friend/ask", a.token, "{\"friendId\":0,\"friendNickname\":\"" + member(b.id).getNickname() + "\"}"));
		a.send("friendRequest", Map.of("otherId", b.id));
		JsonNode friend = b.expect("friendRequest").path("friend");
		assertThat(friend.path("id").asLong()).isEqualTo(a.id);
		assertThat(friend.toString()).doesNotContain(stranger.email());
		json(http("POST", "/member/friend/accept", b.token, "{\"friendId\":" + a.id + "}"));
		b.send("friendResponse", Map.of("otherId", a.id));
		JsonNode accepted = a.expect("friendResponse");
		assertThat(accepted.path("friend").path("id").asLong()).isEqualTo(b.id);
		assertThat(accepted.toString()).doesNotContain(target.email());
	}

	@Test
	@DisplayName("친구가 아닌 사람에게 보낸 대전 신청은 거절된다")
	void matchRequestNeedsFriendship() {
		GameClient a = login();
		GameClient b = login();
		a.send("matchRequest", Map.of("otherId", b.id));
		a.expect("matchRefuse");
		b.expectNothing();
	}

	@Test
	@DisplayName("알림을 되풀이해 보내도 일부만 전달되고, 다시 접속해도 제한이 이어진다")
	void limitsLobbyEvents() {
		Account account = signup();
		GameClient a = login(account);
		GameClient b = login();
		befriend(a, b);
		for (int i = 0; i < 200; i++) a.send("friendResponse", Map.of("otherId", b.id));
		a.close();
		assertThat(a.closeCode()).isEqualTo(1000);
		a = login(account);
		for (int i = 0; i < 200; i++) a.send("friendResponse", Map.of("otherId", b.id));
		b.send("test", "끝");
		int delivered = 0;
		for (String type = b.nextType(); !type.equals("test"); type = b.nextType()) {
			if (type.equals("friendResponse")) delivered++;
		}
		assertThat(delivered).isBetween(20, 40);
	}

	@Test
	@DisplayName("한 회원이 접속을 끝없이 되풀이하면 잠시 막고, 다른 회원은 그대로 접속한다")
	void limitsReconnects() {
		Account account = signup();
		for (int i = 0; i < 15; i++) login(account).close(); // 새로고침 등 정상적인 재접속
		int refused = 0;
		for (int i = 0; i < 30; i++) {
			GameClient client = open(account.id());
			client.auth(account.token());
			client.send("logout", "");
			if (client.closeCode() == 1013) refused++;
		}
		assertThat(refused).isPositive();
		login();
	}
}
