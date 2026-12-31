package com.urs.spellit.websocket;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 연결은 살아 있는데 진행하지 않아 상대를 기다리게 하는 플레이어 */
@TestPropertySource(properties = {"socket.turn-timeout=2s"})
class TurnTimeoutTest extends SocketTestSupport {

	@Test
	@DisplayName("카드를 고르지 않으면 패배한다. 엉뚱한 메시지를 계속 보내도 마찬가지다")
	void lateCardSelectionLoses() throws InterruptedException {
		GameClient[] p = match(login(), login());
		startReady(p);
		p[0].send("attackTurn", Map.of("cards", p[0].deck));
		p[1].expect("otherReady");
		for (int i = 0; i < 3; i++) {
			Thread.sleep(500);
			p[1].send("attackTurn", Map.of("cards", List.of()));
			p[0].send("attackTurn", Map.of("cards", p[0].deck));
		}
		assertThat(p[0].expect("otherDrop").path("result").asString()).isEqualTo("win");
		assertThat(p[1].closeCode()).isEqualTo(1001);
		assertOnlyResult(p[0], "win");
		assertOnlyResult(p[1], "lose");
	}

	@Test
	@DisplayName("영창을 끝내지 않으면 그 카드의 주인이 패배한다")
	void unfinishedSpellLoses() {
		GameClient[] p = match(login(), login());
		startReady(p);
		attack(p);
		assertThat(p[1].expect("otherDrop").path("result").asString()).isEqualTo("win");
		assertOnlyResult(p[0], "lose");
		assertOnlyResult(p[1], "win");
	}

	@Test
	@DisplayName("둘 다 고르는 중이면 오래 걸려도 끝나지 않고, 진행할 때마다 다시 센다")
	void thinkingTogetherIsNotLimited() throws InterruptedException {
		GameClient[] p = match(login(), login());
		startReady(p);
		Thread.sleep(3500);
		attack(p);
		for (int i = 0; i < 2; i++) {
			Thread.sleep(1200);
			p[i].send("spellEnd", "");
			p[1 - i].expect("otherSpell");
			p[1 - i].expect("spellEnd");
		}
		Thread.sleep(1200);
		for (GameClient c : p) {
			c.expectNothing();
			assertOnlyResult(c, null);
		}
	}
}
