package com.urs.spellit.websocket;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 접속 중인 회원의 소켓. 회원 한 명에 소켓은 하나다. */
@Component
public class ConnectionRegistry {
	private final Map<Long, SocketConnection> connections = new ConcurrentHashMap<>();

	/** @return 같은 회원이 쓰던 이전 소켓, 없으면 null */
	SocketConnection put(SocketConnection connection) {
		return connections.put(connection.getMemberId(), connection);
	}

	boolean remove(SocketConnection connection) {
		return connections.remove(connection.getMemberId(), connection);
	}

	boolean isCurrent(SocketConnection connection) {
		return connections.get(connection.getMemberId()) == connection;
	}

	boolean isOnline(long memberId) {
		return connections.containsKey(memberId);
	}

	/** @return 접속 중이 아니면 null */
	SocketConnection get(long memberId) {
		return connections.get(memberId);
	}

	boolean send(long memberId, TextMessage message) {
		SocketConnection connection = connections.get(memberId);
		if (connection == null) return false;
		connection.send(message);
		return true;
	}
}
