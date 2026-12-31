package com.urs.spellit.websocket;

import com.urs.spellit.game.entity.CardEntity;
import com.urs.spellit.common.util.KeyedRateLimiter;
import com.urs.spellit.member.MemberRepository;
import com.urs.spellit.member.MemberService;
import com.urs.spellit.security.jwt.AccessTokenService;
import com.urs.spellit.security.jwt.AccessTokenService.AuthenticatedMember;
import com.urs.spellit.security.token.TokensRevokedEvent;
import com.urs.spellit.websocket.dto.PlayerDto;
import com.urs.spellit.websocket.dto.RoomInfo;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** 소켓의 인증, 생존 확인, 이벤트 분배 */
@Component
@RequiredArgsConstructor
public class SocketRoomHandler extends TextWebSocketHandler {
	/** 토큰이 없거나 유효하지 않음. 다시 로그인해야 한다 */
	static final CloseStatus UNAUTHORIZED = new CloseStatus(4401, "unauthorized");
	/** 제한 시간 안에 인증하지 않음 */
	static final CloseStatus AUTH_TIMEOUT = new CloseStatus(4408, "auth timeout");
	/** 같은 회원이 다른 곳에서 접속함 */
	static final CloseStatus REPLACED = new CloseStatus(4409, "replaced");
	static final int MAX_MESSAGE_SIZE = 16 * 1024;
	static final int MAX_VOICE_SIGNAL_SIZE = 8 * 1024;

	private final Logger logger = LoggerFactory.getLogger(SocketRoomHandler.class);
	private final MemberService memberService;
	private final MemberRepository memberRepository;
	private final AccessTokenService accessTokenService;
	private final RoomManager roomManager;
	private final ConnectionRegistry connectionRegistry;

	@Value("${socket.auth-timeout}")
	private Duration authTimeout;
	@Value("${socket.ping-interval}")
	private Duration pingInterval;
	@Value("${socket.idle-timeout}")
	private Duration idleTimeout;
	@Value("${socket.turn-timeout}")
	private Duration turnTimeout;

	// 화면을 누를 때마다 한 번씩 보내는 이벤트. 다시 접속해도 이어서 센다
	private final KeyedRateLimiter<Long> lobbyLimiter = new KeyedRateLimiter<>(30, 1, 10_000, System::nanoTime);
	// 접속할 때마다 친구들에게 알리는 작업이 한 줄로 쌓이므로, 접속을 반복해 다른 게임의 결과까지 늦추지 못하게 한다
	private final KeyedRateLimiter<Long> connectLimiter = new KeyedRateLimiter<>(30, 1, 10_000, System::nanoTime);
	private final Map<String, SocketConnection> connections = new ConcurrentHashMap<>(); // 인증 전 소켓 포함
	private final ScheduledExecutorService scheduler =
			Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("socket-check").daemon().factory());

	@PostConstruct
	void startChecking() {
		scheduler.scheduleWithFixedDelay(this::checkConnections, 1, 1, TimeUnit.SECONDS);
	}

	@PreDestroy
	void stopChecking() {
		scheduler.shutdownNow();
	}

	@Override
	public void afterConnectionEstablished(WebSocketSession session) {
		session.setTextMessageSizeLimit(MAX_MESSAGE_SIZE);
		connections.put(session.getId(), new SocketConnection(session));
	}

	@Override
	protected void handlePongMessage(WebSocketSession session, PongMessage message) {
		SocketConnection connection = connections.get(session.getId());
		if (connection != null) connection.received();
	}

	@Override
	protected void handleTextMessage(WebSocketSession session, TextMessage message) {
		SocketConnection connection = connections.get(session.getId());
		if (connection == null || connection.isClosing()) return;
		connection.received();
		if (!connection.allowMessage()) {
			logger.warn("메시지를 너무 많이 보낸 소켓을 닫았습니다. memberId : {}", connection.getMemberId());
			close(connection, CloseStatus.POLICY_VIOLATION);
			return;
		}
		JsonNode input;
		try {
			input = SocketMessages.parse(message.getPayload());
		} catch (JacksonException e) {
			input = null;
		}
		if (input == null || !input.isObject()) {
			reject(connection, "잘못된 형식의 메시지입니다.");
			return;
		}
		String event = input.path("event").asString("");
		try {
			if (event.equals("auth")) {
				authenticate(connection, input.path("data").path("token").asString(""));
			} else if (event.equals("logout")) {
				close(connection, CloseStatus.NORMAL);
			} else if (!connection.isAuthenticated()) {
				close(connection, UNAUTHORIZED);
			} else {
				handleEvent(connection, event, input);
			}
		} catch (RuntimeException e) {
			// 토큰이나 메시지 내용은 남기지 않는다
			logger.error("소켓 메시지 처리에 실패했습니다. memberId : {}", connection.getMemberId(), e);
			if (connection.isAuthenticated()) {
				connection.send(SocketMessages.error("요청을 처리하지 못했습니다."));
			} else {
				close(connection, CloseStatus.SERVER_ERROR);
			}
		}
	}

	private void authenticate(SocketConnection connection, String token) {
		AuthenticatedMember member;
		try {
			member = accessTokenService.authenticate(token).orElse(null);
		} catch (DataAccessException | TransactionException e) {
			throw e; // 토큰 문제가 아니므로 다시 연결하면 된다
		} catch (RuntimeException e) { // Refresh Token 등
			member = null;
		}
		// 소켓의 회원은 바뀌지 않는다
		if (member == null || (connection.isAuthenticated() && connection.getMemberId() != member.memberId())) {
			close(connection, UNAUTHORIZED);
			return;
		}
		boolean first = !connection.isAuthenticated();
		if (first && !connectLimiter.tryAcquire(member.memberId())) {
			close(connection, CloseStatus.SERVICE_OVERLOAD); // 화면은 간격을 늘리며 다시 연결한다
			return;
		}
		connection.authenticate(member.memberId(), member.nickname(), member.expiresAt());
		connection.send(SocketMessages.of("authenticated", Map.of("memberId", member.memberId())));
		if (!first) return;
		SocketConnection previous = roomManager.connect(connection);
		if (previous != null) previous.close(REPLACED);
		// 인증하는 사이에 끊어졌으면 afterConnectionClosed 가 먼저 지나갔을 수 있다
		if (!connections.containsValue(connection)) roomManager.disconnect(connection);
		// 인증하는 사이에 로그아웃하거나 비밀번호를 바꿨으면 onTokensRevoked 가 이 소켓을 찾지 못했을 수 있다
		if (accessTokenService.authenticate(token).isEmpty()) close(connection, UNAUTHORIZED);
	}

	/** 로그아웃한 회원의 소켓은 닫고, 비밀번호를 바꾼 회원의 소켓은 새 토큰으로 다시 인증하게 한다 */
	@TransactionalEventListener
	public void onTokensRevoked(TokensRevokedEvent event) {
		SocketConnection connection = connectionRegistry.get(event.memberId());
		if (connection == null) return;
		if (event.loggedOut()) {
			close(connection, UNAUTHORIZED);
		} else {
			connection.revokeToken();
		}
	}

	private void handleEvent(SocketConnection connection, String event, JsonNode input) {
		long memberId = connection.getMemberId();
		long claimedId = SocketMessages.getLong(input, "memberId");
		if (claimedId != 0 && claimedId != memberId) {
			reject(connection, "로그인한 회원과 memberId 가 다릅니다.");
			return;
		}
		long roomId = SocketMessages.getLong(input, "roomId");
		JsonNode data = input.path("data");
		long otherId = SocketMessages.getLong(data, "otherId");
		switch (event) {
			case "test": // 연결 유지용
				connection.send(testMessage(data));
				break;
			case "login": // auth 에서 이미 처리됨
				break;
			case "leaveMatch":
				roomManager.leave(memberId, roomId);
				break;
			case "voiceSignal": // 음성 채팅 연결 정보. 네트워크 주소가 들어 있으므로 로그에 남기지 않는다
				relayVoiceSignal(connection, roomId, data);
				break;
			case "loading", "readyTurn", "attackTurn", "spell", "combo", "comboEnd", "spellEnd",
				 "defenseTurn", "settleTurn", "gameOver":
				// 토큰이 만료되어도 하던 게임은 끝까지 한다
				RoomInfo finished = roomManager.handleGameEvent(connection, event, roomId, data);
				if (finished != null) finishGame(finished);
				break;
			case "matchStart", "matchRequest", "matchResponse", "friendRequest", "friendResponse":
				if (connection.isTokenExpired()) {
					close(connection, UNAUTHORIZED);
					break;
				}
				handleLobbyEvent(connection, event, roomId, otherId, data);
				break;
			default:
				reject(connection, "알 수 없는 이벤트입니다.");
		}
	}

	private void relayVoiceSignal(SocketConnection connection, long roomId, JsonNode data) {
		if (!connection.allowVoiceSignal() || data.isMissingNode()) return;
		TextMessage message = SocketMessages.of("voiceSignal", data);
		if (!SocketMessages.isWellFormed(data.toString())) {
			reject(connection, "잘못된 문자가 들어 있습니다.");
			return;
		}
		if (message.getPayload().length() > MAX_VOICE_SIGNAL_SIZE) {
			reject(connection, "음성 연결 정보가 너무 깁니다.");
			return;
		}
		roomManager.relayVoiceSignal(connection, roomId, message);
	}

	private void handleLobbyEvent(SocketConnection connection, String event, long roomId, long otherId, JsonNode data) {
		long memberId = connection.getMemberId();
		if (!lobbyLimiter.tryAcquire(memberId)) {
			reject(connection, "잠시 후 다시 시도해 주세요.");
			return;
		}
		switch (event) {
			case "matchStart": // 빠른 매치 눌렀을 때
				roomManager.quickMatch(getPlayer(connection));
				break;
			case "matchRequest": // 친구랑 매치. 친구가 아니면 접속하지 않은 사람에게 신청한 것과 같다
				roomManager.invite(getPlayer(connection), memberService.isFriend(memberId, otherId) ? otherId : 0);
				break;
			case "matchResponse":
				if (data.path("response").asBoolean(false)) {
					roomManager.acceptInvite(getPlayer(connection), roomId);
				} else {
					roomManager.refuseInvite(memberId, otherId);
				}
				break;
			case "friendRequest", "friendResponse":
				// 화면은 REST 로 저장한 뒤에 이 알림을 보낸다
				if (!(event.equals("friendRequest") ? memberService.hasRequestedFriend(memberId, otherId)
						: memberService.isFriend(memberId, otherId))) break;
				Map<String, Object> infoMap = new HashMap<>();
				infoMap.put("memberId", memberId);
				if (event.equals("friendResponse")) infoMap.put("nickname", connection.getNickname());
				infoMap.put("friend", memberService.findPublicInfo(memberId));
				SocketConnection other = connectionRegistry.get(otherId);
				if (other != null) other.sendIfNotBusy(SocketMessages.of(event, infoMap));
				break;
		}
	}

	/** 결과는 서버가 판정한 대로 기록하고 각자에게 알린다 */
	private void finishGame(RoomInfo room) {
		Map<Long, String> results = new HashMap<>();
		for (PlayerDto me : room.getPlayerList()) {
			results.put(me.getMemberId(), me.getHp() > 0 ? "win" : room.getOther(me).getHp() > 0 ? "lose" : "draw");
		}
		try {
			memberService.recordResults(results);
		} catch (RuntimeException e) {
			logger.error("전적 저장에 실패했습니다. memberId : {}", results.keySet(), e);
		}
		for (PlayerDto me : room.getPlayerList()) {
			me.getConnection().send(SocketMessages.of("gameOver", Map.of("result", results.get(me.getMemberId()))));
		}
	}

	@Override
	public void handleTransportError(WebSocketSession session, Throwable exception) {
		// 비정상 종료. 이어서 afterConnectionClosed 가 호출된다
		logger.debug("소켓 전송 오류", exception);
	}

	@Override
	public void afterConnectionClosed(WebSocketSession session, CloseStatus closeStatus) {
		SocketConnection connection = connections.remove(session.getId());
		if (connection == null) return;
		connection.closed(closeStatus);
		roomManager.disconnect(connection);
	}

	/** 인증하지 않는 소켓과, 종료 신호 없이 사라진 소켓(네트워크 끊김)을 정리한다 */
	private void checkConnections() {
		long now = System.nanoTime();
		for (SocketConnection connection : connections.values()) {
			try {
				if (!connection.isAuthenticated() && now - connection.getConnectedAt() > authTimeout.toNanos()) {
					close(connection, AUTH_TIMEOUT);
				} else if (now - connection.getLastReceivedAt() > idleTimeout.toNanos()) {
					close(connection, CloseStatus.GOING_AWAY);
				} else if (now - connection.getLastPingAt() > pingInterval.toNanos()) {
					connection.pinged();
					connection.send(new PingMessage()); // 브라우저가 자동으로 응답한다
				}
			} catch (RuntimeException e) {
				logger.error("소켓 상태 확인에 실패했습니다.", e);
			}
		}
		try {
			// 아무것도 하지 않는 상대 때문에 남은 사람이 나가서 지는 일이 없게 한다. 소켓을 닫으면 나간 것으로 처리된다
			roomManager.findStalled(turnTimeout).forEach(connection -> close(connection, CloseStatus.GOING_AWAY));
		} catch (RuntimeException e) {
			logger.error("멈춘 게임을 정리하지 못했습니다.", e);
		}
	}

	/** 죽은 소켓은 닫는 데 오래 걸릴 수 있어 상대에게 먼저 알린다 */
	private void close(SocketConnection connection, CloseStatus status) {
		roomManager.disconnect(connection);
		connection.close(status);
	}

	private void reject(SocketConnection connection, String msg) {
		if (connection.isAuthenticated()) {
			connection.send(SocketMessages.error(msg));
		} else {
			close(connection, UNAUTHORIZED);
		}
	}

	/* 회원 정보를 DB 에서 불러와 소켓과 합쳐 PlayerDto 로 만들기 */
	private PlayerDto getPlayer(SocketConnection connection) {
		PlayerDto player = PlayerDto.makePlayerDto(connection,
				memberRepository.findById(connection.getMemberId()).orElseThrow());
		player.setDeck(memberService.getUserDeck(connection.getMemberId()));
		return player;
	}

	private TextMessage testMessage(JsonNode data) {
		List<CardEntity> cardList = new ArrayList<>();
		cardList.add(CardEntity.builder().id(0L).title("영원의 동토").cost(4).spell("이야호").damage(150).build());
		cardList.add(CardEntity.builder().id(1L).title("화염탄").cost(10).spell("후랴빳빠라").damage(95800).build());
		Map<String, Object> infoMap = new HashMap<>();
		infoMap.put("test는 어떻게 되었나??", cardList);
		infoMap.put("되돌려주마", data.isMissingNode() ? null : data);
		return SocketMessages.of("test", infoMap);
	}
}
