import React, { createContext, useEffect, useMemo, useRef } from 'react';
import  { costActions } from "@/store/cost"
import { useDispatch, useSelector, useStore } from 'react-redux';

// import store from "@/store/";
import { RootState } from '@/store';
import { playerActions } from "@/store/player";
import { matchingActions } from './matching';
import { attackActions } from './attack';
import { roomActions } from "@/store/room";
import { friendsActions } from './friends';
import { UserEntityType } from '@/utils/Types';
import { WEBSOCKET_URL } from '@/utils/config';
import { gameActions } from './game';
import { settleActions } from './settle';
import { authActions } from './auth';
import { resetMatch } from './match';
import { noticeActions } from './notice';
import { userActions } from './user';
import { onSessionExpired } from '@/utils/API';
import { clearTokens, getAccessToken, getValidToken, SessionExpiredError } from '@/utils/auth';
import { createTimers } from '@/utils/timers';
import { tokenExpiresAt } from '@/utils/token';

const WebSocketContext = createContext<any>(null);
export { WebSocketContext };

// 서버가 정한 종료 코드
const CLOSE_UNAUTHORIZED = 4401; // 토큰이 만료됐거나 로그아웃됨
const CLOSE_REPLACED = 4409;     // 같은 회원이 다른 곳에서 접속함

const SESSION_EXPIRED = '로그인이 만료되었습니다.\n다시 로그인해 주세요.';

/** 상대를 찾는 중이거나 게임 중 (결과 화면은 제외) */
const isMatching = ({ matching, game }: RootState) =>
  matching.connected || (window.location.pathname === '/matching' && !game.resultTurn);

  
export const WebSocketProvider =  ({ children }: { children: React.ReactNode }) => {
  const dispatch = useDispatch();
  const store = useStore<RootState>();
  const loggedInId = useSelector((state: RootState) => state.user.id);

  // 인증까지 끝난 소켓. 렌더링과 무관하게 하나만 유지한다
  const readyRef = useRef<WebSocket | null>(null);
  // 인증되기 전에 보낸 메시지
  const queueRef = useRef<string[]>([]);

  const voiceListenersRef = useRef(new Set<(signal: any) => void>());

  const value = useMemo(() => {
    const send = (data: any) => {
      const message = JSON.stringify(data);
      const ws = readyRef.current;
      if (ws && ws.readyState === WebSocket.OPEN) {
        ws.send(message);
      } else {
        queueRef.current.push(message);
      }
    }
    // 음성 채팅 연결 정보를 받을 함수를 등록하고, 해제하는 함수를 돌려준다
    const onVoiceSignal = (listener: (signal: any) => void) => {
      voiceListenersRef.current.add(listener);
      return () => voiceListenersRef.current.delete(listener);
    }
    return { send, onVoiceSignal };
  }, []);

  const closeMatch = (message: string) => {
    dispatch(resetMatch());
    dispatch(noticeActions.show({ message, to: '/home' }));
  };

  const endSession = (message: string) => {
    if (!getAccessToken()) return; // 이미 로그아웃함
    clearTokens();
    dispatch(resetMatch());
    dispatch(userActions.logout());
    dispatch(authActions.logout());
    dispatch(noticeActions.show({ message, to: '/login' }));
  };

  const handleMessage = (content: any) => {
    const type = content.type;
    const info = content.info;
    if (type === 'test') {
      console.log('test입니다.')
      // dispatch(costActions.set(info.data));
      console.log(content);
      
    } else if (type === 'entQueue') {
      console.log('entQueue 입니다.')

    } else if (type === 'connected') {
        console.log('connected 입니다.')
        // 매칭되는 사이에 화면을 벗어났으면 바로 나간다
        if (window.location.pathname !== '/matching') {
          value.send({ event: 'leaveMatch', roomId: info.roomInfo.roomId, data: '' });
          return;
        }
        console.log('roomInfo있나 확인', info.room)
        console.log(info)
        // 매칭 성공했을 때 player의 p1은 나, p2는 상대방에 넣음
        if (info.roomInfo.playerList[0].memberId === store.getState().user.id ) {
          dispatch(playerActions.setP1(info.roomInfo.playerList[0]))
          dispatch(playerActions.setP2(info.roomInfo.playerList[1]))
        } else {
          dispatch(playerActions.setP1(info.roomInfo.playerList[1]))
          dispatch(playerActions.setP2(info.roomInfo.playerList[0]))
        }
        dispatch(matchingActions.connected())
        // room 정보 설정
        dispatch(roomActions.setRoom(info.roomInfo))

        // 턴 수 초기화
        dispatch(settleActions.setTurnCount());

    } else if (type === 'loaded') {
      console.log('loaded 입니다.')
      console.log(info);
      dispatch(matchingActions.p2Loading())
      // dispatch(gameActions.endReady())

    } else if (type === 'otherReady'){
      console.log('otherReady 입니다.') 
      dispatch(matchingActions.setOtherReady(true))
      
    }else if (type === 'toReady') {
      console.log('toReady 입니다.')
      dispatch(gameActions.endAttack())
      dispatch(gameActions.endCombo())
      dispatch(gameActions.endSettle())
      dispatch(gameActions.startReady())
      dispatch(gameActions.setIdxZero())
      dispatch(matchingActions.setOtherReady(false))
      dispatch(settleActions.clearP1Combo())
      dispatch(settleActions.clearP2Combo())
      dispatch(gameActions.clearAccuracy())
      dispatch(costActions.set(info.cost))
      console.log('toReady에서 info.cost로 받은 cost', info.cost)
      
    } else if (type === 'toAttack') {
      console.log('toAttack 입니다.')
      
      // 이번 턴에 진행될 공격들 셋팅
      // dispatch(attackActions.playersDeckList(info.attackCards));
      dispatch(gameActions.setAttacks(info.attackCards))
      
      // readyTurn 끝냄
      dispatch(gameActions.endReady())

      // attackTurn 시작
      dispatch(gameActions.startAttack())
      // setTimeout(() => {
      // }, 1000);

      // console.log('toAttack에 websocket에서 찍는',info)
      // setTimeout(() => {
      // }, 1000);

    } else if (type === 'otherSpell') {
      console.log('otherSpell 입니다.')
      console.log(info)
      console.log(info.damage)
      // ranscript idx만 필요
      if(info.damage.damage === -1) {
        // console.log('===================dasdasdasd==================')
        // console.log('transcriptIdx : ', info.damage.transcriptIdx)
        // console.log('=================asdasda====================')
        dispatch(attackActions.setTranIdx(info.damage.transcriptIdx));
      // damage 값만 필요
      } else {
        dispatch(settleActions.percentList(info.damage.damage));
      }
      // dispatch(attackActions.attackInfo(info.spell));
      
    } else if (type === 'combo') {
      console.log('combo 입니다.')
      dispatch(gameActions.startCombo())

    } else if (type === 'comboEnd') {
      console.log('comboEnd 입니다.')
      dispatch(gameActions.endCombo());
      dispatch(gameActions.setIdx());
    } else if (type === 'spellEnd') {
      dispatch(gameActions.setIdx());
    } else if (type === 'toDefense') {
      console.log('toDefense 입니다.')
      console.log('toDefense에 들어오는 combo',info.combo)
      dispatch(settleActions.setP2Combo(info.combo))
      dispatch(gameActions.endAttack())
      dispatch(gameActions.endCombo())
      dispatch(gameActions.startDefense())

      // 애매하지만 이쯤에서 setAttackCheck 리셋
      dispatch(gameActions.setAttackCheck())
    
    } else if (type === 'toSettle') {
    // } else if (type === 'settle') {
      console.log('toSettle 입니다.')
      dispatch(gameActions.setOtherDefense(info.defense))
      dispatch(gameActions.endDefense())
      dispatch(gameActions.startSettle())

      
    } else if (type === 'gameOver') {
      console.log('gameOver입니다.')
      dispatch(settleActions.percentListClear());
      dispatch(gameActions.endSettle())
      // dispatch(gameActions.endGame())
      dispatch(gameActions.startResult())
      console.log('gameOver에서 찍는', info.result)
      dispatch(gameActions.setResult(info.result))
      dispatch(matchingActions.reset())
      dispatch(costActions.reset())

    } else if (type === 'friendLogin') {
      const friendId = info.friendId;
      const friendNickname = info.friendNickname;
      console.log(friendNickname + '님이 접속하였습니다.');
      dispatch(friendsActions.loginFriend(friendId));

    } else if (type === 'friendLogout') {
      const friendId = info.friendId;
      const friendNickname = info.friendNickname;
      console.log(friendNickname + '님이 로그아웃 하였습니다.');
      dispatch(friendsActions.logoutFriend(friendId));

    } else if (type === 'friendRequest') {
      const f = info.friend;
      const friend: UserEntityType = {
        deck: [],
        email: f.email,
        exp: f.exp,
        gameCharacterEntity: f.gameCharacter,
        id: f.id,
        level: f.level,
        nickname: f.nickname,
        playCount: f.playCount,
        winCount: f.winCount,
        loseCount: f.loseCount,
        drawCount: f.drawCount,
        profileMsg: f.profileMsh,
        isOnline: f.isOnline,
        isPlaying: f.isPlaying
      }
      dispatch(friendsActions.fillFriendWaitsList(friend));

    } else if (type === 'friendResponse') {
      const f = info.friend;
      const friend: UserEntityType = {
        deck: [],
        email: f.email,
        exp: f.exp,
        gameCharacterEntity: f.gameCharacter,
        id: f.id,
        level: f.level,
        nickname: f.nickname,
        playCount: f.playCount,
        winCount: f.winCount,
        loseCount: f.loseCount,
        drawCount: f.drawCount,
        profileMsg: f.profileMsh,
        isOnline: f.isOnline,
        isPlaying: f.isPlaying
      }
      dispatch(friendsActions.fillFriendsList(friend))
    } else if (type === 'playStart') {
      const friendId = info.friendId;
      const friendNickname = info.friendNickname;
      console.log(friendNickname + '님이 게임을 시작하였습니다.');
      dispatch(friendsActions.playStartFriend(friendId));
    } else if (type === 'playEnd') {
      const friendId = info.friendId;
      const friendNickname = info.friendNickname;
      console.log(friendNickname + '님이 게임을 시작하였습니다.');
      dispatch(friendsActions.playEndFriend(friendId));
    } else if (type === 'matchRequest') {
      const roomId = info.roomId;
      const f = info.friend;
      const friend: UserEntityType = {
        deck: [],
        email: f.email,
        exp: f.exp,
        gameCharacterEntity: f.gameCharacter,
        id: f.memberId,
        level: f.level,
        nickname: f.nickname,
        playCount: f.playCount,
        winCount: f.winCount,
        loseCount: f.loseCount,
        drawCount: f.drawCount,
        profileMsg: f.profileMsh,
        isOnline: f.isOnline,
        isPlaying: f.isPlaying
      }
      dispatch(friendsActions.setMatchRequestPlayer(friend));
      dispatch(friendsActions.setMatchRequestRoomId(roomId));
      dispatch(friendsActions.setMatchRequestModalFlag(true));
    } else if (type === 'matchRefuse') {
      closeMatch('상대방이 대전 신청을\n받을 수 없습니다.');
    } else if (type === 'otherDrop') {
      const { matching, room, player, friends } = store.getState();
      if (matching.connected ? info.roomId !== room.roomId : info.roomId !== friends.matchRequestRoomId) return;
      // 전적은 서버가 이미 기록했다
      const name = matching.connected ? `${player.p2?.nickname}님` : '상대방';
      closeMatch(info.reason === 'unavailable'
        ? '상대방이 대전 신청을\n취소했습니다.'
        : `${name}이 나가서\n${info.result === 'win' ? '대전에서 승리했습니다!' : '대전이 종료되었습니다.'}`);
    } else if (type === 'voiceSignal') {
      voiceListenersRef.current.forEach((listener) => listener(info));
    } else if (type === 'error') {
      console.warn('서버가 요청을 거부했습니다.', info.msg);
    }
    else {
      console.log('그런 이벤트는 없습니다.')
    }
  }

  // 로그인한 동안에만 연결한다. 끊기면 다시 연결하고, 매번 첫 메시지로 토큰을 보내 인증한다
  useEffect(() => {
    if (!loggedInId) return;
    let stopped = false;
    let ws: WebSocket | null = null;
    let timers = createTimers();
    let attempts = 0;
    let rejectedToken: string | null = null;

    const retry = () => {
      attempts += 1;
      timers.after(connect, Math.min(1000 * attempts, 10000));
    };

    const connect = async () => {
      let token: string;
      try {
        token = await getValidToken(rejectedToken);
      } catch (error) {
        if (stopped) return;
        if (error instanceof SessionExpiredError) endSession(SESSION_EXPIRED);
        else retry();
        return;
      }
      if (stopped) return;

      const socket = new WebSocket(WEBSOCKET_URL);
      ws = socket;
      const authenticate = (token: string) =>
        socket.send(JSON.stringify({ event: 'auth', data: { token } }));

      // 만료되면 매칭을 시작할 수 없으므로, 연결을 유지한 채 미리 새 토큰으로 바꾼다
      const scheduleRefresh = (token: string) => {
        const delay = Math.max(tokenExpiresAt(token) - Date.now() - 50 * 1000, 60 * 1000);
        timers.after(() => {
          getValidToken()
            .then((newToken) => {
              if (stopped || socket.readyState !== WebSocket.OPEN) return;
              if (newToken !== token) authenticate(newToken);
              scheduleRefresh(newToken);
            })
            .catch((error) => {
              // 다시 로그인해야 하더라도 하던 게임은 끝까지 하고, 다음 요청에서 안내한다
              if (!stopped && !(error instanceof SessionExpiredError)) scheduleRefresh(token);
            });
        }, delay);
      };

      socket.onopen = () => {
        console.log("connected to " + WEBSOCKET_URL);
        authenticate(token);
      };

      socket.onmessage = (e) => {
        const content = JSON.parse(e.data);
        if (content.type !== 'authenticated') {
          handleMessage(content);
          return;
        }
        if (readyRef.current === socket) return; // 토큰만 새로 바꿈
        attempts = 0;
        rejectedToken = null;
        readyRef.current = socket;
        queueRef.current.splice(0).forEach((message) => socket.send(message));
        // 프록시의 유휴 연결 종료 방지 (서버는 test 이벤트를 그대로 되돌려준다)
        timers.every(() => {
          if (socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify({ event: 'test', data: '' }));
        }, 30000);
        scheduleRefresh(token);
      };

      socket.onerror = () => console.log("connection error " + WEBSOCKET_URL);

      socket.onclose = ({ code }) => {
        console.log("disconnect from " + WEBSOCKET_URL, code);
        if (stopped) return;
        timers.clear();
        timers = createTimers();
        const wasReady = readyRef.current === socket;
        readyRef.current = null;
        if (code === CLOSE_REPLACED) {
          endSession('다른 곳에서 로그인하여\n연결이 종료되었습니다.');
          return;
        }
        // 끊기면 서버가 대기열과 게임에서 내보내므로 이어서 할 수 없다
        if (wasReady && isMatching(store.getState())) {
          queueRef.current = [];
          const isStarted = window.location.pathname.startsWith('/game/');
          closeMatch(`서버와 연결이 끊겨\n대전이 종료되었습니다.${isStarted ? '\n패배로 기록될 수 있습니다.' : ''}`);
        }
        if (code === CLOSE_UNAUTHORIZED) {
          // 한 번은 토큰을 재발급받아 다시 시도한다
          if (rejectedToken) {
            endSession(SESSION_EXPIRED);
            return;
          }
          rejectedToken = token;
          connect();
          return;
        }
        retry();
      };
    };

    connect();
    return () => {
      stopped = true;
      timers.clear();
      readyRef.current = null;
      queueRef.current = [];
      ws?.close();
    };
  }, [loggedInId]);

  useEffect(() => onSessionExpired(() => endSession(SESSION_EXPIRED)), []);

  return (
    <WebSocketContext.Provider value={value}>
      {children}
    </WebSocketContext.Provider>
  );
};