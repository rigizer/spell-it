package com.urs.spellit.websocket;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** 친구 요청의 결과를 상태 코드와 문구로 알려준다 */
class FriendRequestTest extends SocketTestSupport {

	@Test
	@DisplayName("닉네임이나 id 로 요청하면 상대의 id 를 받고, 상대의 대기 목록에 한 번 나타난다")
	void sendsRequest() {
		Account me = signup();
		Account byNickname = signup();
		Account byId = signup();
		assertThat(json(ask(me, nickname(byNickname))).asLong()).isEqualTo(byNickname.id());
		assertThat(json(askById(me, byId.id())).asLong()).isEqualTo(byId.id());
		for (Account other : List.of(byNickname, byId)) assertThat(waits(other)).containsExactly(me.id());
	}

	@ParameterizedTest
	@ValueSource(strings = {"없는닉네임", "a' or '1'='1", "a\ud800", "닉네임은열글자까지쓸수있습니다"})
	@DisplayName("없는 닉네임이면 404 이다")
	void unknownNickname(String nickname) {
		expectError(ask(signup(), nickname), 404, "MEMBER_NOT_FOUND", "존재하지 않는 회원입니다.");
	}

	@ParameterizedTest
	@ValueSource(strings = {"{\"friendNickname\":\"\",\"friendId\":0}", "{\"friendNickname\":\"  \"}", "{\"friendNickname\":null}", "{}"})
	@DisplayName("닉네임을 입력하지 않으면 400 이다")
	void emptyNickname(String body) {
		expectError(http("POST", "/member/friend/ask", signup().token(), body), 400, "INVALID_NICKNAME", "닉네임을 입력해 주세요.");
	}

	@Test
	@DisplayName("탈퇴한 회원은 없는 회원과 똑같이 응답한다")
	void withdrawnMember() {
		Account me = signup();
		Account left = signup();
		json(http("POST", "/auth/withdrawal", left.token(), ""));
		String unknown = ask(me, "없는닉네임").body();
		for (HttpResponse<String> response : List.of(ask(me, nickname(left)), askById(me, left.id()), askById(me, 999999999))) {
			assertThat(response.statusCode()).isEqualTo(404);
			assertThat(response.body()).isEqualTo(unknown);
		}
	}

	@Test
	@DisplayName("나에게는 요청할 수 없다")
	void self() {
		Account me = signup();
		expectError(ask(me, nickname(me)), 400, "SELF_FRIEND", "나에게는 친구 요청을 보낼 수 없습니다.");
		assertThat(waits(me)).isEmpty();
	}

	@Test
	@DisplayName("이미 요청했거나, 요청받았거나, 친구이면 409 로 구분해 알려준다")
	void existingRelations() {
		Account a = signup();
		Account b = signup();
		json(ask(a, nickname(b)));
		expectError(ask(a, nickname(b)), 409, "ALREADY_REQUESTED", "이미 친구 요청을 보낸 상대입니다.");
		expectError(ask(b, nickname(a)), 409, "REQUEST_RECEIVED", "상대가 이미 친구 요청을 보냈습니다.\n친구 목록에서 수락해 주세요.");
		assertThat(waits(b)).containsExactly(a.id());
		assertThat(waits(a)).isEmpty();

		json(http("POST", "/member/friend/accept", b.token(), "{\"friendId\":" + a.id() + "}"));
		expectError(ask(a, nickname(b)), 409, "ALREADY_FRIEND", "이미 친구입니다.");
		expectError(askById(b, a.id()), 409, "ALREADY_FRIEND", "이미 친구입니다.");
		assertThat(waits(a)).isEmpty();
		assertThat(waits(b)).isEmpty();
	}

	@Test
	@DisplayName("동시에 여러 번 요청해도 한 번만 저장한다")
	void concurrentRequests() {
		Account a = signup();
		Account b = signup();
		String nickname = nickname(b);
		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			List<Integer> statuses = IntStream.range(0, 8)
					.mapToObj(i -> CompletableFuture.supplyAsync(() -> ask(a, nickname).statusCode(), executor)).toList()
					.stream().map(CompletableFuture::join).sorted().toList();
			assertThat(statuses).isEqualTo(List.of(200, 409, 409, 409, 409, 409, 409, 409));
		}
		assertThat(waits(b)).containsExactly(a.id());
	}

	private void expectError(HttpResponse<String> response, int status, String code, String message) {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
		JsonNode body = GameClient.MAPPER.readTree(response.body());
		assertThat(body.path("code").asString()).isEqualTo(code);
		assertThat(body.path("message").asString()).isEqualTo(message);
	}

	private HttpResponse<String> ask(Account account, String nickname) {
		return http("POST", "/member/friend/ask", account.token(),
				"{\"friendId\":0,\"friendNickname\":" + quote(nickname) + "}");
	}

	private HttpResponse<String> askById(Account account, long friendId) {
		return http("POST", "/member/friend/ask", account.token(), "{\"friendEmail\":\"\",\"friendId\":" + friendId + "}");
	}

	/** 짝이 없는 서로게이트도 보낼 수 있게 모두 이스케이프한다 */
	private String quote(String text) {
		StringBuilder escaped = new StringBuilder("\"");
		for (char c : text.toCharArray()) escaped.append("\\u%04x".formatted((int) c));
		return escaped.append('"').toString();
	}

	private String nickname(Account account) {
		return member(account.id()).getNickname();
	}

	private List<Long> waits(Account account) {
		return json(http("GET", "/member/friend/wait", account.token(), null)).valueStream().map(w -> w.path("id").asLong()).toList();
	}
}
