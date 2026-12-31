package com.urs.spellit.websocket.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.web.socket.TextMessage;

import java.util.List;

@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class RoomInfo {
	private long roomId;
	private int totalTurn;
	private int cost;
	/*
	0: 로딩, 1: 준비, 2: 공격, 3: 방어, 4: 정산, 5: 게임 끝
	*/
	private int turn;
	private boolean[] isReady = new boolean[2];
	private List<PlayerDto> playerList;
	private boolean gameOver;

	// 아래는 서버 내부 상태로, 메시지에 담지 않는다
	/* 대기 화면(turn 0)에서 loading 을 보낸 플레이어 */
	@JsonIgnore
	private boolean[] loaded = new boolean[2];
	/* 이번 공격 턴의 카드 수, 앞쪽 firstCardCount 장이 선공의 카드 */
	@JsonIgnore
	private int cardCount;
	@JsonIgnore
	private int firstCardCount;
	/* 지금 영창 중인 카드의 순번과 정확도 전송 여부 */
	@JsonIgnore
	private int cardIdx;
	@JsonIgnore
	private boolean cardScored;
	/* 지금 카드에서 콤보 발동을 알렸는지 */
	@JsonIgnore
	private boolean comboSent;
	/* 게임이 마지막으로 진행된 시각 (System.nanoTime) */
	@JsonIgnore
	private long progressedAt = System.nanoTime();

	public void sendMessage(TextMessage msg) {
		for (PlayerDto p : playerList) {
			p.getConnection().send(msg);
		}
	}
	public PlayerDto getPlayer(long memberId) {
		for (PlayerDto p : playerList) {
			if(p.getMemberId() == memberId) return p;
		}
		return null;
	}
	public PlayerDto getOther(PlayerDto me) {
		return playerList.get(0) == me ? playerList.get(1) : playerList.get(0);
	}
	public void setPlayersPriority() {
		int firstPlayer = (int) (Math.random() * 2);
		if(firstPlayer == 0) {
			playerList.get(0).setIsFirst(1);
		}else {
			playerList.get(1).setIsFirst(1);
		}
		playerList.sort((o1, o2) ->  o2.getIsFirst() - o1.getIsFirst());
	}
	public int getRandomCost() {
		int rand = (int) (Math.random() * 4 + cost);
		return rand;
	}
	public void nextLevel() {
		totalTurn++;
		cost += 2;
		for(PlayerDto p : playerList) {
			p.getSelectedCards().clear();
			p.setDefence(false);
		}
	}

}
