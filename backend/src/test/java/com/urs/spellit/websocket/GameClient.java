package com.urs.spellit.websocket;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

/** 브라우저 역할을 하는 테스트용 소켓 */
class GameClient implements WebSocket.Listener {
	private static final HttpClient HTTP = HttpClient.newHttpClient();
	static final JsonMapper MAPPER = JsonMapper.builder().build();

	final long id;
	final CompletableFuture<Integer> closed = new CompletableFuture<>();
	private final BlockingQueue<JsonNode> received = new LinkedBlockingQueue<>();
	private final StringBuilder text = new StringBuilder();
	private final WebSocket socket;
	private volatile boolean frozen;
	String token;
	long roomId;
	JsonNode deck;

	GameClient(int port, long id, String origin) {
		this.id = id;
		WebSocket.Builder builder = HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5));
		if (origin != null) builder.header("Origin", origin);
		socket = builder.buildAsync(URI.create("ws://localhost:" + port + "/api/socket"), this).join();
	}

	void raw(String message) {
		socket.sendText(message, true).join();
	}

	void send(String event, Object data) {
		send(event, id, data);
	}

	void send(String event, long memberId, Object data) {
		Map<String, Object> message = new HashMap<>();
		message.put("event", event);
		message.put("memberId", memberId);
		message.put("roomId", roomId);
		message.put("data", data);
		raw(MAPPER.writeValueAsString(message));
	}

	void auth(String token) {
		raw(MAPPER.writeValueAsString(Map.of("event", "auth", "data", Map.of("token", token))));
	}

	/** 다음 메시지가 type 인지 확인하고 info 를 돌려준다 */
	JsonNode expect(String type) {
		JsonNode message = next();
		assertThat(message.path("type").asString()).as(message.toString()).isEqualTo(type);
		return message.path("info");
	}

	String nextType() {
		return next().path("type").asString();
	}

	JsonNode nextMessage() {
		return next();
	}

	/** 대기열을 거쳤든 아니든 매칭된 방 정보를 돌려준다 */
	JsonNode expectRoomAfterQueue() {
		JsonNode message = next();
		if (message.path("type").asString().equals("entQueue")) message = next();
		assertThat(message.path("type").asString()).isEqualTo("connected");
		return message.path("info").path("roomInfo");
	}

	/** 앞서 보낸 메시지가 모두 처리될 때까지 기다리고, 그동안 받은 것이 없는지 확인한다 */
	void expectNothing() {
		send("test", "");
		expect("test");
	}

	private JsonNode next() {
		try {
			JsonNode message = received.poll(5, TimeUnit.SECONDS);
			assertThat(message).as("메시지가 오지 않음").isNotNull();
			return message;
		} catch (InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}

	int closeCode() {
		try {
			return closed.get(5, TimeUnit.SECONDS);
		} catch (Exception e) {
			throw new AssertionError("소켓이 닫히지 않음", e);
		}
	}

	void close() {
		socket.sendClose(WebSocket.NORMAL_CLOSURE, "");
	}

	/** 네트워크가 끊긴 것처럼 핑에도 응답하지 않는다 */
	void freeze() {
		frozen = true;
	}

	/** 종료 신호 없이 끊는다 */
	void abort() {
		socket.abort();
	}

	@Override
	public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
		text.append(data);
		if (last) {
			received.add(MAPPER.readTree(text.toString()));
			text.setLength(0);
		}
		if (!frozen) webSocket.request(1);
		return null;
	}

	@Override
	public CompletionStage<?> onPing(WebSocket webSocket, ByteBuffer message) {
		if (!frozen) webSocket.request(1);
		return null;
	}

	@Override
	public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
		closed.complete(statusCode);
		return null;
	}

	@Override
	public void onError(WebSocket webSocket, Throwable error) {
		closed.completeExceptionally(error);
	}
}
