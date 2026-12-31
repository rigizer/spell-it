package com.urs.spellit.websocket;

import com.urs.spellit.SpellitApplication;
import com.urs.spellit.member.model.entity.Member;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.ContextClosedEvent;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** 게임 도중 나간 사람의 패배 처리 */
class ForfeitTest extends SocketTestSupport {

	@ParameterizedTest
	@ValueSource(strings = {"leaveMatch", "close", "abort", "logout", "freeze", "replaced", "tooBig", "matchStart"})
	@DisplayName("어떤 방법으로 나가도 나간 쪽은 1패, 남은 쪽은 1승")
	void leaverLosesHoweverTheyLeave(String how) {
		Account account = signup();
		GameClient leaver = login(account);
		GameClient remaining = login();
		startReady(match(leaver, remaining));
		switch (how) {
			case "close" -> leaver.close();
			case "abort" -> leaver.abort();
			case "freeze" -> leaver.freeze();
			case "replaced" -> {
				login(account);
				assertThat(leaver.closeCode()).isEqualTo(4409);
			}
			case "tooBig" -> leaver.send("test", "a".repeat(SocketRoomHandler.MAX_MESSAGE_SIZE + 1));
			default -> leaver.send(how, "");
		}
		if (how.equals("freeze")) sleep(5000); // idle-timeout 이 지나야 알 수 있다
		assertThat(remaining.expect("otherDrop").path("result").asString()).isEqualTo("win");
		assertOnlyResult(leaver, "lose");
		assertOnlyResult(remaining, "win");
	}

	@ParameterizedTest
	@ValueSource(strings = {"leaveMatch", "close", "logout"})
	@DisplayName("대기열, 초대, 시작 전 화면에서 나가면 기록하지 않는다")
	void leavingBeforeStartIsNotRecorded(String how) {
		GameClient queued = login();
		queued.send("matchStart", "");
		queued.expect("entQueue");
		GameClient inviter = login();
		GameClient invitee = login();
		befriend(inviter, invitee);
		inviter.send("matchRequest", Map.of("otherId", invitee.id));
		invitee.expect("matchRequest");
		leave(queued, how);
		leave(inviter, how);

		GameClient[] p = match(login(), login());
		p[0].send("readyTurn", ""); // 한 명만 준비된 상태
		leave(p[0], how);
		JsonNode info = p[1].expect("otherDrop");
		assertThat(info.path("result").isNull()).isTrue();
		p[1].expectNothing();
		for (GameClient c : List.of(queued, inviter, invitee, p[0], p[1])) assertOnlyResult(c, null);
	}

	@RepeatedTest(10)
	@DisplayName("둘이 거의 동시에 나가면 한쪽만 1패, 다른 쪽은 1승")
	void bothLeavingRecordsOneWinAndOneLoss() {
		GameClient[] p = match(login(), login());
		startReady(p);
		Stream.of(p).parallel().forEach(GameClient::abort);
		awaitOneWinAndOneLoss(p);
	}

	@RepeatedTest(10)
	@DisplayName("정상 종료와 이탈이 겹쳐도 한 번만 기록한다")
	void gameOverRacingWithDisconnectRecordsOnce() {
		GameClient[] p = match(login(), login());
		playTurn(p, 300, 200);
		for (GameClient c : p) c.expect("toReady");
		attack(p);
		castAll(p);
		for (GameClient c : p) c.send("defenseTurn", Map.of("combo", 0));
		for (GameClient c : p) c.expect("toDefense");
		for (GameClient c : p) c.send("settleTurn", Map.of("defense", false));
		for (GameClient c : p) c.expect("toSettle");
		p[0].send("gameOver", Map.of("hp", 100));
		Stream.<Runnable>of(() -> p[1].send("gameOver", Map.of("hp", 0)), p[0]::abort).parallel().forEach(Runnable::run);
		awaitOneWinAndOneLoss(p);
		// 남은 쪽은 자기 전적에 맞는 결과를 한 번만 받는다
		JsonNode message = p[1].nextMessage();
		if (message.path("type").asString().equals("error")) message = p[1].nextMessage(); // 방이 먼저 없어진 뒤 보낸 gameOver
		boolean won = member(p[1].id).getWinCount() == 1;
		assertThat(message.path("type").asString()).isEqualTo(won ? "otherDrop" : "gameOver");
		assertThat(message.path("info").path("result").asString()).isEqualTo(won ? "win" : "lose");
		p[1].expectNothing();
	}

	@Test
	@DisplayName("다시 매칭한 게임에서 나가면 새 게임만 기록한다")
	void rematchIsRecordedSeparately() {
		GameClient a = login();
		GameClient b = login();
		startReady(match(a, b));
		a.send("leaveMatch", "");
		b.expect("otherDrop");
		a.send("leaveMatch", ""); // 이미 끝난 게임에는 영향이 없다
		a.expectNothing();
		assertOnlyResult(a, "lose");
		assertOnlyResult(b, "win");
		startReady(match(a, b));
		b.abort();
		assertThat(a.expect("otherDrop").path("result").asString()).isEqualTo("win");
		for (GameClient c : List.of(a, b)) {
			assertThat(member(c.id).getPlayCount()).isEqualTo(2);
			assertThat(member(c.id).getWinCount()).isEqualTo(1);
			assertThat(member(c.id).getLoseCount()).isEqualTo(1);
		}
	}

	@Test
	@DisplayName("서버가 꺼지며 끊긴 게임은 기록하지 않지만, 그 직전에 나간 기록은 저장한다")
	void shutdownIsNotAForfeit() {
		GameClient[] left;
		GameClient[] selecting;
		GameClient[] attacking;
		try (ConfigurableApplicationContext server = new SpringApplicationBuilder(SpellitApplication.class)
				.run("--server.port=0")) {
			port = server.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
			selecting = match(login(), login());
			startReady(selecting);
			attacking = match(login(), login());
			startReady(attacking);
			attack(attacking);
			left = match(login(), login());
			startReady(left);
			left[0].send("leaveMatch", "");
			left[0].expectNothing(); // 이탈은 처리됐고 저장은 끝나지 않았을 수 있다

			// 종료가 시작된 뒤에 끊기는 소켓도 이탈이 아니다
			server.publishEvent(new ContextClosedEvent(server));
			attacking[0].abort();
			assertThat(attacking[1].expect("otherDrop").path("result").isNull()).isTrue();
		}
		for (GameClient c : selecting) assertThat(c.closeCode()).isIn(1001, 1006);
		for (GameClient[] p : List.of(selecting, attacking)) {
			for (GameClient c : p) {
				assertOnlyResult(c, null);
			}
		}
		assertOnlyResult(left[0], "lose");
		assertOnlyResult(left[1], "win");
		clients.clear(); // 접속 상태는 다음 서버가 시작할 때 초기화된다
	}

	private void leave(GameClient client, String how) {
		if (how.equals("close")) {
			client.close();
		} else {
			client.send(how, "");
		}
	}

	private void awaitOneWinAndOneLoss(GameClient[] p) {
		await(() -> member(p[0].id).getPlayCount() > 0 && member(p[1].id).getPlayCount() > 0);
		await(() -> !member(p[0].id).getIsPlaying() && !member(p[1].id).getIsPlaying()); // 남은 처리까지 끝났다
		Member winner = member(p[0].id).getWinCount() == 1 ? member(p[0].id) : member(p[1].id);
		assertOnlyResult(winner.getId().equals(p[0].id) ? p[0] : p[1], "win");
		assertOnlyResult(winner.getId().equals(p[0].id) ? p[1] : p[0], "lose");
	}

	private void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}
}
