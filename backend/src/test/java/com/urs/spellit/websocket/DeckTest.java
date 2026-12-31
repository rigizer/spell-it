package com.urs.spellit.websocket;

import com.urs.spellit.game.DeckRepository;
import com.urs.spellit.game.entity.CardEntity;
import com.urs.spellit.game.entity.DeckEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** 덱 저장 */
class DeckTest extends SocketTestSupport {
	@Autowired
	private DeckRepository deckRepository;

	@Test
	@DisplayName("카드를 5장까지 순서대로 저장한다")
	void savesDeck() {
		Account account = signup();
		for (List<Integer> ids : List.of(List.of(14, 2, 3, 9, 1), List.of(7), List.<Integer>of(), List.of(6))) {
			assertThat(ids(json(save(account, ids)))).isEqualTo(ids);
			assertThat(ids(json(http("GET", "/member/deck", account.token(), null)))).isEqualTo(ids);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"[{\"id\":1},{\"id\":2},{\"id\":3},{\"id\":4},{\"id\":5},{\"id\":6}]", "[{\"id\":999}]", "[{\"id\":0}]",
			"[{\"id\":6},{\"id\":6}]", "[{\"id\":1},{\"id\":2},{\"id\":3},{\"id\":4},{\"id\":1}]", "[{\"id\":6},{\"id\":\"6\"}]",
			"[{}]", "[null]", "null", "{}", "", "[{\"id\":\"x\"}]"})
	@DisplayName("규칙에 맞지 않는 덱은 저장하지 않고 이전 덱을 유지한다")
	void rejectsInvalidDeck(String body) {
		Account account = signup();
		List<Integer> before = ids(json(http("GET", "/member/deck", account.token(), null)));
		assertThat(before).hasSize(5);
		assertThat(http("POST", "/member/deck", account.token(), body).statusCode()).isEqualTo(400);
		assertThat(ids(json(http("GET", "/member/deck", account.token(), null)))).isEqualTo(before);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {"[{\"id\":6},{\"id\":6}] | 같은 카드는 한 장만 넣을 수 있습니다.", "[{\"id\":999}] | 존재하지 않는 카드입니다.",
			"[{\"id\":1},{\"id\":2},{\"id\":3},{\"id\":4},{\"id\":5},{\"id\":6}] | 카드는 5장까지 고를 수 있습니다."})
	@DisplayName("덱을 저장하지 못한 이유를 알려준다")
	void explainsInvalidDeck(String body, String message) {
		HttpResponse<String> response = http("POST", "/member/deck", signup().token(), body);
		assertThat(response.statusCode()).isEqualTo(400);
		assertThat(GameClient.MAPPER.readTree(response.body()).path("code").asString()).isEqualTo("INVALID_DECK");
		assertThat(GameClient.MAPPER.readTree(response.body()).path("message").asString()).isEqualTo(message);
	}

	@Test
	@DisplayName("지나치게 큰 요청은 읽지 않고 거부한다")
	void rejectsHugeBody() throws Exception {
		Account account = signup();
		String huge = "[" + "{\"id\":1},".repeat(100_000) + "{\"id\":1}]";
		assertThat(http("POST", "/member/deck", account.token(), huge).statusCode()).isEqualTo(413);
		assertThat(http("POST", "/auth/login", null, huge).statusCode()).isEqualTo(413);
		assertThat(deckRepository.countByMember_Id(account.id())).isEqualTo(5);
		// 길이를 밝히지 않고 보내도 피할 수 없다
		try (HttpClient client = HttpClient.newHttpClient()) {
			HttpRequest chunked = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
					.header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream("{}".getBytes()))).build();
			assertThat(client.send(chunked, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(411);
		}
	}

	@Test
	@DisplayName("동시에 저장해도 실패하거나 섞이지 않는다")
	void concurrentSavesDoNotMix() {
		Account account = signup();
		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			for (int round = 0; round < 10; round++) {
				List<List<Integer>> decks = IntStream.rangeClosed(1, 8).mapToObj(i -> List.of(i, i + 1, i + 2, i + 3, i + 4)).toList();
				List<CompletableFuture<HttpResponse<String>>> saves = decks.stream()
						.map(deck -> CompletableFuture.supplyAsync(() -> save(account, deck), executor)).toList();
				CompletableFuture<HttpResponse<String>> rejected =
						CompletableFuture.supplyAsync(() -> save(account, List.of(14, 14)), executor);
				assertThat(saves).allSatisfy(s -> assertThat(s.join().statusCode()).as(s.join().body()).isEqualTo(200));
				assertThat(rejected.join().statusCode()).isEqualTo(400);
				assertThat(deckRepository.countByMember_Id(account.id())).isEqualTo(5);
				assertThat(decks).contains(ids(json(http("GET", "/member/deck", account.token(), null))));
			}
		}
	}

	@Test
	@DisplayName("예전에 5장 넘게 저장된 덱은 5장까지만 쓰고, 다시 저장하면 정리된다")
	void trimsOversizedDeck() {
		Account account = signup();
		for (int i = 0; i < 4; i++) {
			deckRepository.save(DeckEntity.builder().member(member(account.id())).card(CardEntity.builder().id(6L).build()).build());
		}
		assertThat(ids(json(http("GET", "/member/deck", account.token(), null)))).hasSize(5);
		assertThat(json(http("GET", "/member/info", account.token(), null)).path("deck")).hasSize(5);
		json(save(account, List.of(1, 2)));
		assertThat(deckRepository.countByMember_Id(account.id())).isEqualTo(2);
	}

	@Test
	@DisplayName("예전에 같은 카드가 여러 장 저장된 덱은 그대로 쓰고, 겹치지 않게 다시 저장할 수 있다")
	void keepsLegacyDuplicatesUntilSaved() {
		Account account = signup();
		json(save(account, List.of(1, 2, 3)));
		for (int i = 0; i < 2; i++) {
			deckRepository.save(DeckEntity.builder().member(member(account.id())).card(CardEntity.builder().id(6L).build()).build());
		}
		List<Integer> legacy = List.of(1, 2, 3, 6, 6);
		assertThat(ids(json(http("GET", "/member/deck", account.token(), null)))).isEqualTo(legacy);
		assertThat(ids(json(http("GET", "/member/info", account.token(), null)).path("deck"))).isEqualTo(legacy);

		GameClient[] p = match(login(account), login());
		GameClient me = p[0].id == account.id() ? p[0] : p[1];
		assertThat(ids(me.deck)).isEqualTo(legacy);
		playTurn(p, 500, 0);
		p[0].expect("gameOver");

		assertThat(save(account, legacy).statusCode()).isEqualTo(400);
		assertThat(ids(json(http("GET", "/member/deck", account.token(), null)))).isEqualTo(legacy);
		json(save(account, List.of(1, 2, 3, 6)));
		assertThat(ids(json(http("GET", "/member/deck", account.token(), null)))).isEqualTo(List.of(1, 2, 3, 6));
	}

	private HttpResponse<String> save(Account account, List<Integer> ids) {
		return http("POST", "/member/deck", account.token(),
				"[" + String.join(",", ids.stream().map(id -> "{\"id\":" + id + ",\"title\":\"x\",\"cost\":0}").toList()) + "]");
	}

	private List<Integer> ids(JsonNode deck) {
		return deck.valueStream().map(c -> c.path("id").asInt()).toList();
	}
}
