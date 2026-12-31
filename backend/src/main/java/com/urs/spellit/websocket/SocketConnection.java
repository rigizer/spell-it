package com.urs.spellit.websocket;

import com.urs.spellit.common.util.RateLimiter;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Queue;

/**
 * 소켓 하나와 그 소켓에서 인증된 회원.
 * 보내는 쪽은 큐에 넣기만 하고, 실제 전송은 소켓마다 한 번에 한 스레드가 순서대로 한다.
 * 그래서 여러 스레드가 동시에 보내도 안전하고, 느린 상대 때문에 다른 방이 멈추지 않는다.
 */
public class SocketConnection {
	static final int MAX_PENDING_MESSAGES = 512;

	private final WebSocketSession session;
	private final long connectedAt = System.nanoTime();
	private volatile long lastReceivedAt = connectedAt;
	private volatile long lastPingAt = connectedAt;

	// 인증 전에는 null
	private volatile Long memberId;
	private volatile String nickname;
	private volatile Instant tokenExpiresAt;

	// 가장 많이 보내는 이벤트는 음성 인식이 한꺼번에 알려주는 영창 위치다. 가장 긴 주문이 55자이고 글자마다 한 번만 보낸다
	private final RateLimiter messageLimiter = new RateLimiter(600, 60, System::nanoTime);
	// 연결 한 번에 후보 주소 등 수십 개가 한꺼번에 오간다
	private final RateLimiter voiceSignalLimiter = new RateLimiter(100, 10, System::nanoTime);

	private final Queue<WebSocketMessage<?>> pending = new ArrayDeque<>();
	private CloseStatus closeStatus;
	private boolean sending;

	public SocketConnection(WebSocketSession session) {
		this.session = session;
	}

	void authenticate(long memberId, String nickname, Instant tokenExpiresAt) {
		this.nickname = nickname;
		this.tokenExpiresAt = tokenExpiresAt;
		this.memberId = memberId;
	}

	public boolean isAuthenticated() {
		return memberId != null;
	}

	public Long getMemberId() {
		return memberId;
	}

	public String getNickname() {
		return nickname;
	}

	public boolean isTokenExpired() {
		return !Instant.now().isBefore(tokenExpiresAt);
	}

	/** 비밀번호를 바꿔 토큰이 무효가 되었다. 새 토큰으로 다시 인증하기 전에는 만료된 것과 같다 */
	void revokeToken() {
		tokenExpiresAt = Instant.MIN;
	}

	/** @return 정상적인 클라이언트가 보낼 수 없을 만큼 많이 보냈으면 false */
	boolean allowMessage() {
		return messageLimiter.tryAcquire();
	}

	boolean allowVoiceSignal() {
		return voiceSignalLimiter.tryAcquire();
	}

	long getConnectedAt() {
		return connectedAt;
	}

	long getLastReceivedAt() {
		return lastReceivedAt;
	}

	void received() {
		lastReceivedAt = System.nanoTime();
	}

	long getLastPingAt() {
		return lastPingAt;
	}

	void pinged() {
		lastPingAt = System.nanoTime();
	}

	public synchronized boolean isClosing() {
		return closeStatus != null;
	}

	public synchronized void send(WebSocketMessage<?> message) {
		if (closeStatus != null) return;
		if (pending.size() >= MAX_PENDING_MESSAGES) { // 받지 못하는 상대에게 끝없이 쌓지 않는다
			pending.clear();
			close(CloseStatus.SESSION_NOT_RELIABLE);
			return;
		}
		pending.add(message);
		startSending();
	}

	/** 상대가 보낸 만큼 전달되는 메시지. 밀려 있으면 버려서, 상대 때문에 이 소켓이 끊기지 않게 한다 */
	public synchronized void sendIfNotBusy(WebSocketMessage<?> message) {
		if (pending.size() < MAX_PENDING_MESSAGES / 2) send(message);
	}

	/** 이미 넣은 메시지까지 보낸 뒤에 닫는다 */
	public synchronized void close(CloseStatus status) {
		if (closeStatus != null) return;
		closeStatus = status;
		startSending();
	}

	/** 컨테이너가 이미 닫은 소켓이면 남은 메시지를 버린다 */
	synchronized void closed(CloseStatus status) {
		if (closeStatus == null) closeStatus = status;
		pending.clear();
	}

	private void startSending() {
		if (sending) return;
		sending = true;
		Thread.startVirtualThread(this::sendPending);
	}

	private void sendPending() {
		try {
			while (true) {
				WebSocketMessage<?> message;
				CloseStatus status;
				synchronized (this) {
					message = pending.poll();
					status = closeStatus;
					if (message == null && status == null) {
						sending = false;
						return;
					}
				}
				if (message == null) {
					session.close(status);
					return;
				}
				session.sendMessage(message);
			}
		} catch (IOException | RuntimeException e) {
			// 끊어진 소켓. 닫고 나면 afterConnectionClosed 에서 정리된다
			closed(CloseStatus.SESSION_NOT_RELIABLE);
			try {
				session.close(CloseStatus.SESSION_NOT_RELIABLE);
			} catch (IOException | RuntimeException ignored) {
			}
		}
	}
}
