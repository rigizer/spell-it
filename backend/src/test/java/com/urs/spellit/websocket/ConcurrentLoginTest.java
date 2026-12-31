package com.urs.spellit.websocket;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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

	@Test
	@DisplayName("비밀번호를 바꾸는 동안 이전 비밀번호로 로그인해도 바꾼 뒤에는 쓸 수 없다")
	void loginOverlappingPasswordChangeIsRevoked() {
		for (int round = 0; round < 8; round++) {
			Account account = signup();
			String login = account.credentials();
			String change = body("originPassword", "pw", "password", "new", "passwordConfirm", "new");
			try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
				List<CompletableFuture<HttpResponse<String>>> logins = IntStream.range(0, 8).mapToObj(i -> CompletableFuture.supplyAsync(
						() -> http("POST", "/auth/login", null, login),
						CompletableFuture.delayedExecutor(i * 20L, TimeUnit.MILLISECONDS, executor))).toList();
				json(http("PUT", "/auth/changepwd", account.token(), change));
				for (HttpResponse<String> response : logins.stream().map(CompletableFuture::join).toList()) {
					if (response.statusCode() != 200) continue;
					String token = json(response).path("accessToken").asString();
					assertThat(http("GET", "/member/info", token, null).statusCode()).isEqualTo(401);
				}
			}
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
