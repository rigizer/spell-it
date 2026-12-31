package com.urs.spellit.websocket;

import com.urs.spellit.member.MemberRepository;
import com.urs.spellit.member.MemberService;
import com.urs.spellit.websocket.dto.PlayerDto;
import com.urs.spellit.websocket.dto.RoomInfo;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.LongFunction;

/**
 * 온라인, 게임 중 상태를 저장하고 친구들에게 알린다.
 * 한 스레드에서 일어난 순서대로 처리하므로 재접속이 겹쳐도 마지막 상태가 남는다.
 */
@Service
@RequiredArgsConstructor
public class PresenceService implements SmartInitializingSingleton {
	private final Logger logger = LoggerFactory.getLogger(PresenceService.class);
	private final MemberService memberService;
	private final MemberRepository memberRepository;
	private final ConnectionRegistry connections;
	private final ExecutorService executor =
			Executors.newSingleThreadExecutor(Thread.ofPlatform().name("presence").daemon().factory());

	/** 서버가 꺼질 때 접속 중이던 회원이 계속 온라인으로 남지 않게, 접속을 받기 전에 초기화한다 */
	@Override
	public void afterSingletonsInstantiated() {
		memberRepository.resetPresence();
	}

	void online(SocketConnection connection) {
		update("friendLogin", connection.getMemberId(), connection.getNickname(), memberService::playerOnline);
	}

	void offline(SocketConnection connection) {
		update("friendLogout", connection.getMemberId(), connection.getNickname(), memberService::playerOffline);
	}

	void playStart(RoomInfo room) {
		for (PlayerDto player : room.getPlayerList()) {
			update("playStart", player.getMemberId(), player.getNickname(), memberService::playerPlayStart);
		}
	}

	void playEnd(RoomInfo room) {
		for (PlayerDto player : room.getPlayerList()) {
			update("playEnd", player.getMemberId(), player.getNickname(), memberService::playerPlayEnd);
		}
	}

	private void update(String type, long memberId, String nickname, LongFunction<List<Long>> save) {
		try {
			executor.execute(() -> {
				try {
					List<Long> friendsId = save.apply(memberId);
					for (Long id : friendsId) {
						connections.send(id, SocketMessages.of(type,
								Map.of("friendId", memberId, "friendNickname", nickname)));
					}
				} catch (RuntimeException e) {
					logger.error("{} 처리에 실패했습니다.", type, e);
				}
			});
		} catch (RejectedExecutionException e) {
			// 서버 종료 중. 다음 시작 때 초기화된다
		}
	}

	@PreDestroy
	void shutdown() {
		executor.shutdown();
	}
}
