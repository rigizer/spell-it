package com.urs.spellit.websocket;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** 같은 계정으로 여러 곳에서 동시에 로그인하는 경우 */
class ConcurrentLoginTest extends SocketTestSupport {
	private static final int LOGINS = 8;

	@Test
	void simultaneousLoginsAllSucceed() {
		for (int round = 0; round < 5; round++) {
			String body = "{\"email\":\"c%1$d@test\",\"password\":\"pw\",\"nickname\":\"c%1$d\"}".formatted(System.currentTimeMillis() % 1_000_000_000);
			json(http("POST", "/auth/signup", null, body));

			loginAtOnce(body);                          // 저장된 Refresh Token 이 없을 때
			List<JsonNode> tokens = loginAtOnce(body);  // 이미 있을 때

			// 마지막으로 저장된 토큰은 재발급에 쓸 수 있다
			assertThat(tokens).anyMatch(t -> http("POST", "/auth/reissue", null, t.toString()).statusCode() == 200);
		}
	}

	private List<JsonNode> loginAtOnce(String body) {
		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			return IntStream.range(0, LOGINS)
					.mapToObj(i -> CompletableFuture.supplyAsync(() -> json(http("POST", "/auth/login", null, body)), executor))
					.toList().stream().map(CompletableFuture::join).toList();
		}
	}
}
