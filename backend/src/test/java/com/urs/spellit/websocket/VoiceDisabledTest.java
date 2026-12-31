package com.urs.spellit.websocket;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@TestPropertySource(properties = "voice.turn.secret=")
class VoiceDisabledTest extends SocketTestSupport {

	@Test
	@DisplayName("TURN_SECRET 이 없으면 비활성화로 응답한다")
	void respondsDisabledWithoutSecret() {
		assertThat(json(http("GET", "/voice/credentials", signup().token(), null)))
				.isEqualTo(GameClient.MAPPER.readTree("{\"enabled\":false}"));
		assertThat(http("GET", "/voice/credentials", null, null).statusCode()).isEqualTo(401);
	}
}
