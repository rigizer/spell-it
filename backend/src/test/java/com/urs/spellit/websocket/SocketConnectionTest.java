package com.urs.spellit.websocket;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SocketConnectionTest {
	private final WebSocketSession session = mock(WebSocketSession.class);
	private final SocketConnection connection = new SocketConnection(session);

	@Test
	@DisplayName("여러 스레드에서 보내도 한 번에 하나씩 순서대로 보낸 뒤 닫는다")
	void sendsInOrderOneAtATimeThenCloses() throws Exception {
		AtomicInteger sending = new AtomicInteger();
		AtomicInteger overlapped = new AtomicInteger();
		List<String> sent = Collections.synchronizedList(new ArrayList<>());
		doAnswer(invocation -> {
			if (sending.incrementAndGet() > 1) overlapped.incrementAndGet();
			Thread.sleep(1);
			sent.add(((TextMessage) invocation.getArgument(0)).getPayload());
			sending.decrementAndGet();
			return null;
		}).when(session).sendMessage(any());

		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			for (int t = 0; t < 8; t++) {
				int thread = t;
				executor.execute(() -> {
					for (int i = 0; i < 25; i++) connection.send(new TextMessage(thread + ":" + i));
				});
			}
		}
		connection.close(CloseStatus.NORMAL);
		connection.send(new TextMessage("닫은 뒤"));

		verify(session, timeout(5000)).close(CloseStatus.NORMAL);
		assertThat(overlapped).hasValue(0);
		assertThat(sent).hasSize(200).doesNotContain("닫은 뒤");
		for (int t = 0; t < 8; t++) {
			String prefix = t + ":";
			assertThat(sent.stream().filter(s -> s.startsWith(prefix)).map(s -> Integer.parseInt(s.substring(2))).toList()).isSorted();
		}
	}

	@Test
	@DisplayName("받지 못하는 상대는 보내는 쪽을 막지 않고 끊는다")
	void dropsStuckPeerWithoutBlockingSender() throws Exception {
		CountDownLatch stuck = new CountDownLatch(1);
		doAnswer(invocation -> {
			stuck.await();
			return null;
		}).when(session).sendMessage(any());

		for (int i = 0; i < SocketConnection.MAX_PENDING_MESSAGES + 2; i++) connection.send(new TextMessage("x"));

		assertThat(connection.isClosing()).isTrue();
		stuck.countDown();
		verify(session, timeout(5000)).close(CloseStatus.SESSION_NOT_RELIABLE);
	}

	@Test
	@DisplayName("상대가 아무리 많이 보내도 받는 쪽은 끊기지 않고 중요한 메시지를 받을 자리가 남는다")
	void dropsRelayedMessagesInsteadOfClosing() throws Exception {
		CountDownLatch stuck = new CountDownLatch(1);
		doAnswer(invocation -> {
			stuck.await();
			return null;
		}).when(session).sendMessage(any());

		for (int i = 0; i < SocketConnection.MAX_PENDING_MESSAGES * 3; i++) connection.sendIfNotBusy(new TextMessage("x"));
		connection.send(new TextMessage("중요"));

		assertThat(connection.isClosing()).isFalse();
		stuck.countDown();
		verify(session, timeout(5000)).sendMessage(new TextMessage("중요"));
	}

	@Test
	@DisplayName("전송에 실패하면 소켓을 닫는다")
	void closesWhenSendingFails() throws Exception {
		doThrow(new IOException("broken pipe")).when(session).sendMessage(any());
		connection.send(new TextMessage("x"));
		verify(session, timeout(5000)).close(CloseStatus.SESSION_NOT_RELIABLE);
	}
}
