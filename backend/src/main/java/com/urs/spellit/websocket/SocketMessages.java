package com.urs.spellit.websocket;

import org.springframework.web.socket.TextMessage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** 소켓 메시지의 JSON 변환 */
final class SocketMessages {
	// 기존 메시지 형식(필드 순서 등)을 유지
	private static final JsonMapper MAPPER = JsonMapper.builderWithJackson2Defaults().build();

	private SocketMessages() {
	}

	static TextMessage of(String type, Object info) {
		HashMap<String, Object> dto = new HashMap<>();
		dto.put("type", type);
		dto.put("info", info);
		return new TextMessage(wellFormed(MAPPER.writeValueAsString(dto)));
	}

	/** 짝이 없는 서로게이트를 보내면 받는 쪽 소켓이 닫히므로 '?' 로 바꾼다 */
	private static String wellFormed(String json) {
		return isWellFormed(json) ? json : new String(json.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
	}

	static boolean isWellFormed(String text) {
		return StandardCharsets.UTF_8.newEncoder().canEncode(text);
	}

	static TextMessage error(String msg) {
		return of("error", Map.of("msg", msg));
	}

	/** @param result 남은 사람의 승리가 기록되었으면 "win", 아니면 null */
	static TextMessage otherDrop(long roomId, String reason, String result) {
		Map<String, Object> info = new HashMap<>();
		info.put("roomId", roomId);
		info.put("reason", reason);
		info.put("result", result);
		return of("otherDrop", info);
	}

	static JsonNode parse(String payload) {
		return MAPPER.readTree(payload);
	}

	/** 숫자가 아니거나 없으면 0 */
	static long getLong(JsonNode node, String key) {
		JsonNode value = node.path(key);
		return value.canConvertToLong() ? value.longValue() : 0;
	}

	/** 숫자가 아니거나 없으면 0, 그 외에는 0~1 로 제한 */
	static double getRatio(JsonNode node, String key) {
		JsonNode value = node.path(key);
		double number = value.isNumber() ? value.doubleValue() : 0;
		return number >= 0 ? Math.min(number, 1) : 0; // NaN 도 0
	}
}
