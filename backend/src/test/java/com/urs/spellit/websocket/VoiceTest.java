package com.urs.spellit.websocket;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@TestPropertySource(properties = {"voice.turn.secret=testsecret", "voice.turn.host=", "voice.turn.port=3478"})
class VoiceTest extends SocketTestSupport {

	@Test
	@DisplayName("음성 연결 정보는 같은 방의 상대에게만 그대로 전달된다")
	void relaysOnlyToOpponent() {
		GameClient[] room1 = match(login(), login());
		GameClient[] room2 = match(login(), login());
		Map<String, Object> data = Map.of("sdp", Map.of("type", "offer", "sdp", "v=0\r\n" + "a".repeat(1500)));
		room1[0].send("voiceSignal", data);
		assertThat(room1[1].expect("voiceSignal")).isEqualTo(GameClient.MAPPER.valueToTree(data));

		// 다른 방의 roomId, 다른 회원의 memberId 로는 보낼 수 없다
		room1[0].roomId = room2[0].roomId;
		room1[0].send("voiceSignal", data);
		room1[0].expectNothing();
		room1[0].send("voiceSignal", room2[0].id, data);
		room1[0].expect("error");
		// 방이 없으면 조용히 버린다
		GameClient outsider = login();
		outsider.roomId = room2[0].roomId;
		outsider.send("voiceSignal", data);
		outsider.expectNothing();
		for (GameClient c : new GameClient[]{room1[1], room2[0], room2[1]}) c.expectNothing();
	}

	@Test
	@DisplayName("너무 크거나 너무 잦은 음성 연결 정보는 전달하지 않는다")
	void limitsSizeAndRate() {
		GameClient[] p = match(login(), login());
		p[0].send("voiceSignal", "a".repeat(SocketRoomHandler.MAX_VOICE_SIGNAL_SIZE));
		p[0].expect("error");
		p[0].raw("{\"event\":\"voiceSignal\",\"roomId\":" + p[0].roomId + "}");
		p[0].expectNothing();
		p[1].expectNothing();
		for (int i = 0; i < 400; i++) p[0].send("voiceSignal", i);
		p[0].expectNothing();
		p[1].send("test", "끝");
		int relayed = 0;
		while (p[1].nextType().equals("voiceSignal")) relayed++;
		assertThat(relayed).isBetween(90, 200);
		// 게임 이벤트에는 영향이 없다
		startReady(p);
	}

	@Test
	@DisplayName("중계 서버 계정은 게임 중인 회원에게만 준다")
	void issuesCredentialsOnlyInRoom() {
		assertThat(http("GET", "/voice/credentials", null, null).statusCode()).isEqualTo(401);
		GameClient a = login();
		GameClient b = login();
		assertThat(http("GET", "/voice/credentials", a.token, null).statusCode()).isEqualTo(403);
		match(a, b);
		JsonNode mine = json(http("GET", "/voice/credentials", a.token, null));
		assertThat(mine.propertyNames()).containsExactlyInAnyOrder("enabled", "host", "port", "username", "credential", "ttl");
		assertThat(mine.path("enabled").asBoolean()).isTrue();
		assertThat(mine.path("host").isNull()).isTrue();
		assertThat(mine.path("port").asInt()).isEqualTo(3478);
		String[] username = mine.path("username").asString().split(":");
		assertThat(Long.parseLong(username[0]) - Instant.now().getEpochSecond())
				.isBetween(mine.path("ttl").asLong() - 5, mine.path("ttl").asLong());
		String otherUser = json(http("GET", "/voice/credentials", b.token, null)).path("username").asString().split(":")[1];
		assertThat(username[1]).isNotEqualTo(otherUser).isNotEqualTo(Long.toString(a.id));
		a.send("leaveMatch", "");
		b.expect("otherDrop");
		assertThat(http("GET", "/voice/credentials", b.token, null).statusCode()).isEqualTo(403);
	}
}
