package com.urs.spellit.websocket;

import com.urs.spellit.game.entity.CardEntity;
import com.urs.spellit.websocket.dto.PlayerDto;
import com.urs.spellit.websocket.dto.RoomInfo;
import com.urs.spellit.websocket.dto.SelectedCardsDto;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.*;

/**
 * 대기열, 친구 대전 초대, 게임 방.
 * 모든 상태는 이 객체의 락 안에서만 바꾼다. 메시지 전송은 큐에 넣기만 하고(SocketConnection)
 * DB 작업은 밖에서 하므로 락을 오래 잡지 않는다.
 */
@Component
@RequiredArgsConstructor
public class RoomManager {
	private final ConnectionRegistry connections;
	private final PresenceService presenceService;

	private boolean shuttingDown;
	private long lastRoomId; // 0 은 방이 없다는 뜻
	private final Map<Long, RoomInfo> rooms = new HashMap<>(); // 회원 id → 게임 중인 방
	private final LinkedHashMap<Long, PlayerDto> readyQueue = new LinkedHashMap<>();
	private final Map<Long, Invite> invites = new HashMap<>(); // 초대한 회원 id → 초대

	private record Invite(long roomId, PlayerDto inviter, long inviteeId) {
	}

	/** 소켓이 닫히기 전에 호출된다 */
	@EventListener(ContextClosedEvent.class)
	public synchronized void shutdown() {
		shuttingDown = true;
	}

	/** @return 같은 회원이 쓰던 이전 소켓, 없으면 null */
	public synchronized SocketConnection connect(SocketConnection connection) {
		SocketConnection previous = connections.put(connection);
		if (previous != null) {
			leaveAll(connection.getMemberId(), "disconnected");
		}
		presenceService.online(connection);
		return previous;
	}

	/** 여러 번 불러도 되고, 이미 새 소켓으로 바뀐 회원에게는 영향을 주지 않는다 */
	public synchronized void disconnect(SocketConnection connection) {
		if (!connection.isAuthenticated() || !connections.remove(connection)) return;
		leaveAll(connection.getMemberId(), "disconnected");
		presenceService.offline(connection);
	}

	/** 화면을 벗어나 대기열, 초대, 게임에서 나간다. roomId 가 있으면 그 방에 있을 때만 나간다 */
	public synchronized void leave(long memberId, long roomId) {
		RoomInfo room = rooms.get(memberId);
		if (room != null && roomId != 0 && room.getRoomId() != roomId) return;
		leaveMatching(memberId, "left");
	}

	/** 빠른 매치 */
	public synchronized void quickMatch(PlayerDto player) {
		if (!connections.isCurrent(player.getConnection()) || resendConnected(player, 0)) return;
		long memberId = player.getMemberId();
		boolean waiting = readyQueue.containsKey(memberId);
		if (!waiting) {
			leaveMatching(memberId, "left");
		}
		if (!waiting && !readyQueue.isEmpty()) {
			startMatch(nextRoomId(), readyQueue.firstEntry().getValue(), player);
			return;
		}
		player.setIdx(0);
		readyQueue.put(memberId, player); // 이미 대기 중이면 순서는 그대로
		player.getConnection().send(SocketMessages.of("entQueue", player));
	}

	/** 친구에게 대전 신청 */
	public synchronized void invite(PlayerDto player, long inviteeId) {
		if (!connections.isCurrent(player.getConnection())) return;
		long memberId = player.getMemberId();
		leaveMatching(memberId, "left");
		player.setIdx(0);
		if (inviteeId == memberId || !connections.isOnline(inviteeId) || rooms.containsKey(inviteeId)) {
			player.getConnection().send(SocketMessages.of("matchRefuse", Map.of()));
			return;
		}
		Invite invite = new Invite(nextRoomId(), player, inviteeId);
		invites.put(memberId, invite);
		connections.send(inviteeId, SocketMessages.of("matchRequest",
				Map.of("roomId", invite.roomId(), "friend", player)));
	}

	public synchronized void acceptInvite(PlayerDto player, long roomId) {
		if (!connections.isCurrent(player.getConnection()) || resendConnected(player, roomId)) return;
		Invite invite = invites.values().stream()
				.filter(i -> i.roomId() == roomId && i.inviteeId() == player.getMemberId())
				.findFirst().orElse(null);
		if (invite == null) { // 신청한 친구가 이미 나갔다
			player.getConnection().send(SocketMessages.otherDrop(roomId, "unavailable", null));
			return;
		}
		leaveMatching(player.getMemberId(), "left");
		startMatch(roomId, invite.inviter(), player);
	}

	public synchronized void refuseInvite(long memberId, long inviterId) {
		Invite invite = invites.get(inviterId);
		if (invite == null || invite.inviteeId() != memberId) return;
		invites.remove(inviterId);
		invite.inviter().getConnection().send(SocketMessages.of("matchRefuse", Map.of()));
	}

	public synchronized boolean isInRoom(long memberId) {
		return rooms.containsKey(memberId);
	}

	/** 음성 채팅 연결 정보를 같은 방의 상대에게만 전달한다. 방이 없으면 버린다 */
	public synchronized void relayVoiceSignal(SocketConnection connection, long roomId, TextMessage message) {
		if (!connections.isCurrent(connection)) return;
		RoomInfo room = rooms.get(connection.getMemberId());
		if (room == null || room.getRoomId() != roomId) return;
		room.getOther(room.getPlayer(connection.getMemberId())).getConnection().sendIfNotBusy(message);
	}

	/** @return 게임이 끝났으면 그 방, 아니면 null */
	public synchronized RoomInfo handleGameEvent(SocketConnection connection, String event, long roomId, JsonNode data) {
		if (!connections.isCurrent(connection)) return null;
		RoomInfo room = rooms.get(connection.getMemberId());
		if (room == null || room.getRoomId() != roomId) {
			connection.send(SocketMessages.error("참여 중인 방이 아닙니다."));
			return null;
		}
		PlayerDto me = room.getPlayer(connection.getMemberId());
		PlayerDto other = room.getOther(me);
		if (!isAllowed(event, room, me)) {
			connection.send(SocketMessages.error("지금은 할 수 없는 동작입니다."));
			return null;
		}
		List<PlayerDto> players = room.getPlayerList();
		switch (event) {
			case "loading": // 로딩 중
				room.getLoaded()[me.getIdx()] = true;
				if (room.getLoaded()[0] && room.getLoaded()[1]) {
					Arrays.fill(room.getLoaded(), false);
					room.sendMessage(SocketMessages.of("loaded", Map.of()));
				}
				break;
			case "readyTurn": // 준비 턴으로
				if (ready(room, me, 1)) startReadyTurn(room);
				break;
			case "attackTurn": // 공격 턴으로(준비 턴에서 세팅한 카드들 넘겨줌)
				List<CardEntity> cards = selectCards(me, data.path("cards"));
				if (cards.isEmpty()) {
					connection.send(SocketMessages.error("사용할 수 있는 카드가 없습니다."));
					break;
				}
				me.setSelectedCards(cards);
				boolean alreadyReady = room.getIsReady()[me.getIdx()];
				if (ready(room, me, 2)) {
					startAttackTurn(room);
				} else if (!alreadyReady) {
					other.getConnection().send(SocketMessages.of("otherReady", Map.of()));
				}
				break;
			case "spell": // 주문 외우면 외운 주문 상대에게
				handleSpell(room, other, data);
				break;
			case "combo": // 100% 달성 시 상대에게 콤보 발동을 알림
				if (!room.isComboSent()) {
					room.setComboSent(true);
					other.getConnection().send(SocketMessages.of("combo", Map.of()));
				}
				break;
			case "comboEnd", "spellEnd": // 카드 한 장의 영창이 끝남
				if (!room.isCardScored()) { // 상대 화면의 정산 순서가 밀리지 않게 채운다
					sendDamage(other, 0);
				}
				room.setCardScored(false);
				room.setComboSent(false);
				room.setCardIdx(room.getCardIdx() + 1);
				room.setProgressedAt(System.nanoTime());
				other.getConnection().send(SocketMessages.of(event, Map.of()));
				break;
			case "defenseTurn": // 디스펠 차례
				me.setMyObj(Map.of("combo", SocketMessages.getRatio(data, "combo")));
				if (ready(room, me, 3)) exchange(players, "toDefense");
				break;
			case "settleTurn": // 정산 차례
				me.setMyObj(Map.of("defense", data.path("defense").asBoolean(false)));
				if (ready(room, me, 4)) exchange(players, "toSettle");
				break;
			case "gameOver": // 게임 끝
				if (!data.path("hp").isNumber()) {
					connection.send(SocketMessages.error("hp 가 필요합니다."));
					break;
				}
				// 체력은 회복되지 않는다
				me.setHp(Math.clamp((long) data.path("hp").doubleValue(), 0, me.getHp()));
				if (ready(room, me, 5)) {
					if (players.stream().allMatch(p -> p.getHp() > 0)) {
						room.setTurn(1);
						startReadyTurn(room);
					} else {
						room.setGameOver(true);
						endMatch(room);
						return room;
					}
				}
				break;
		}
		return null;
	}

	/** 상대를 제한 시간 넘게 기다리게 한 플레이어들의 소켓. 둘 다 아직 준비하지 않았으면 아무도 기다리는 것이 아니다 */
	public synchronized List<SocketConnection> findStalled(Duration limit) {
		long now = System.nanoTime();
		return rooms.values().stream().distinct()
				.filter(room -> room.getTurn() >= 1 && now - room.getProgressedAt() > limit.toNanos())
				.map(this::getAwaited).filter(Objects::nonNull)
				.map(PlayerDto::getConnection).toList();
	}

	/** @return 상대가 기다리고 있는 플레이어, 없으면 null */
	private PlayerDto getAwaited(RoomInfo room) {
		List<PlayerDto> players = room.getPlayerList();
		if (room.getTurn() == 2 && room.getCardIdx() < room.getCardCount()) { // 영창 중인 카드의 주인
			return players.get(room.getCardIdx() < room.getFirstCardCount() ? 0 : 1);
		}
		boolean[] isReady = room.getIsReady();
		if (isReady[0] == isReady[1]) return null;
		return players.stream().filter(p -> !isReady[p.getIdx()]).findFirst().orElse(null);
	}

	/** 지금 단계에서 이 플레이어가 할 수 있는 이벤트인지 확인한다 */
	private boolean isAllowed(String event, RoomInfo room, PlayerDto me) {
		int turn = switch (event) {
			case "loading", "readyTurn" -> 0;
			case "attackTurn" -> 1;
			case "spell", "combo", "comboEnd", "spellEnd", "defenseTurn" -> 2;
			case "settleTurn" -> 3;
			case "gameOver" -> 4;
			default -> -1;
		};
		if (room.getTurn() != turn) return false;
		if (turn != 2 || event.equals("defenseTurn")) return true;
		// 영창은 지금 순번인 카드의 주인만 할 수 있다 (선공의 카드가 먼저)
		boolean first = room.getPlayerList().get(0) == me;
		return room.getCardIdx() < room.getCardCount() && first == (room.getCardIdx() < room.getFirstCardCount());
	}

	private boolean ready(RoomInfo room, PlayerDto me, int nextTurn) {
		boolean[] isReady = room.getIsReady();
		if (!isReady[me.getIdx()]) room.setProgressedAt(System.nanoTime());
		isReady[me.getIdx()] = true;
		if (!isReady[0] || !isReady[1]) return false;
		room.setTurn(nextTurn);
		Arrays.fill(isReady, false);
		return true;
	}

	private void startReadyTurn(RoomInfo room) {
		int cost = room.getRandomCost();
		room.nextLevel();
		for (PlayerDto p : room.getPlayerList()) {
			p.setCost(p.getCost() + cost); // 남은 코스트는 다음 턴으로 넘어간다
		}
		room.sendMessage(SocketMessages.of("toReady", Map.of("cost", cost)));
	}

	/** 카드 내용은 믿지 않고 id 만 받아, 내 덱에 있고 코스트 안에서 쓸 수 있는 카드만 고른다 */
	private List<CardEntity> selectCards(PlayerDto me, JsonNode cards) {
		List<CardEntity> selected = new ArrayList<>();
		int cost = 0;
		for (JsonNode node : cards) {
			long id = SocketMessages.getLong(node, "id");
			CardEntity card = me.getDeck().stream().filter(c -> c.getId() == id).findFirst().orElse(null);
			if (card == null || cost + card.getCost() > me.getCost()) continue;
			cost += card.getCost();
			selected.add(card);
		}
		return selected;
	}

	private void startAttackTurn(RoomInfo room) {
		PlayerDto first = room.getPlayerList().get(0);
		PlayerDto second = room.getPlayerList().get(1);
		room.setFirstCardCount(first.getSelectedCards().size());
		room.setCardCount(first.getSelectedCards().size() + second.getSelectedCards().size());
		room.setCardIdx(0);
		room.setCardScored(false);
		room.setComboSent(false);
		for (PlayerDto me : room.getPlayerList()) {
			me.setCost(me.getCost() - me.getSelectedCards().stream().mapToInt(CardEntity::getCost).sum());
			List<SelectedCardsDto> attackCards = new ArrayList<>();
			for (PlayerDto owner : room.getPlayerList()) {
				for (CardEntity c : owner.getSelectedCards()) {
					attackCards.add(new SelectedCardsDto(c, owner == me));
				}
			}
			me.getConnection().send(SocketMessages.of("toAttack", Map.of("attackCards", attackCards)));
		}
	}

	private void handleSpell(RoomInfo room, PlayerDto other, JsonNode data) {
		JsonNode damage = data.path("damage");
		if (damage.isNumber() && damage.doubleValue() == -1) { // 외우는 중인 글자 위치
			other.getConnection().sendIfNotBusy(SocketMessages.of("otherSpell", Map.of("damage",
					Map.of("damage", -1, "transcriptIdx", Math.max(0, SocketMessages.getLong(data, "transcriptIdx"))))));
		} else if (!room.isCardScored()) { // 카드 한 장의 정확도는 한 번만
			room.setCardScored(true);
			sendDamage(other, SocketMessages.getRatio(data, "damage"));
		}
	}

	private void sendDamage(PlayerDto other, double damage) {
		other.getConnection().send(SocketMessages.of("otherSpell", Map.of("damage",
				Map.of("damage", damage, "transcriptIdx", -1))));
	}

	private void exchange(List<PlayerDto> players, String type) {
		players.get(0).getConnection().send(SocketMessages.of(type, players.get(1).getMyObj()));
		players.get(1).getConnection().send(SocketMessages.of(type, players.get(0).getMyObj()));
	}

	private long nextRoomId() {
		return ++lastRoomId;
	}

	private void startMatch(long roomId, PlayerDto player, PlayerDto joined) {
		for (PlayerDto p : List.of(player, joined)) {
			readyQueue.remove(p.getMemberId());
			invites.remove(p.getMemberId());
			refuseInvitesTo(p.getMemberId());
		}
		player.setIdx(0);
		joined.setIdx(1);
		RoomInfo room = new RoomInfo();
		room.setRoomId(roomId);
		room.setCost(8);
		room.setPlayerList(new ArrayList<>(List.of(player, joined)));
		room.setPlayersPriority(); // 선공 후공 정해주기, 선공, 후공 순서대로 List 재정렬
		rooms.put(player.getMemberId(), room);
		rooms.put(joined.getMemberId(), room);
		room.sendMessage(SocketMessages.of("connected", Map.of("roomInfo", room)));
		presenceService.playStart(room);
	}

	/** 방금 매칭된 방이 아직 시작 전이면, 겹친 요청으로 보고 방 정보를 다시 보낸다 */
	private boolean resendConnected(PlayerDto player, long roomId) {
		RoomInfo room = rooms.get(player.getMemberId());
		if (room == null || room.getTurn() != 0 || (roomId != 0 && room.getRoomId() != roomId)) return false;
		player.getConnection().send(SocketMessages.of("connected", Map.of("roomInfo", room)));
		return true;
	}

	private void endMatch(RoomInfo room) {
		for (PlayerDto p : room.getPlayerList()) {
			rooms.remove(p.getMemberId());
		}
		presenceService.playEnd(room);
	}

	private void leaveAll(long memberId, String reason) {
		leaveMatching(memberId, reason);
		refuseInvitesTo(memberId);
	}

	private void leaveMatching(long memberId, String reason) {
		readyQueue.remove(memberId);
		invites.remove(memberId);
		RoomInfo room = rooms.get(memberId);
		if (room == null) return;
		PlayerDto leaver = room.getPlayer(memberId);
		PlayerDto remaining = room.getOther(leaver);
		// 방은 락 안에서 한 번만 없어지므로 결과도 한 번만 기록된다.
		// 두 사람 모두 게임 화면에 들어온 뒤(turn 1 이상)에 나가면 패배. 서버가 꺼지며 끊긴 것은 이탈이 아니다
		if (room.getTurn() >= 1 && !shuttingDown) {
			presenceService.forfeit(room.getRoomId(), leaver, remaining, reason);
		} else {
			remaining.getConnection().send(SocketMessages.otherDrop(room.getRoomId(), reason, null));
		}
		endMatch(room);
	}

	private void refuseInvitesTo(long memberId) {
		for (Invite invite : List.copyOf(invites.values())) {
			if (invite.inviteeId() == memberId) refuseInvite(memberId, invite.inviter().getMemberId());
		}
	}
}
