import React, { createContext, useMemo, useRef } from 'react';
import  { costActions } from "@/store/cost"
import { useDispatch, useStore } from 'react-redux';

// import store from "@/store/";
import { RootState } from '@/store';
import { playerActions } from "@/store/player";
import { matchingActions } from './matching';
import attack, { attackActions } from './attack';
import { roomActions } from "@/store/room";
import { friendsActions } from './friends';
import { UserEntityType } from '@/utils/Types';
import { WEBSOCKET_URL } from '@/utils/config';
import { gameActions } from './game';
import { settleActions } from './settle';

const WebSocketContext = createContext<any>(null);
export { WebSocketContext };

  
export const WebSocketProvider =  ({ children }: { children: React.ReactNode }) => {
  const webSocketUrl = WEBSOCKET_URL
  
  // 렌더링과 무관하게 소켓은 하나만 유지한다
  const wsRef = useRef<WebSocket | null>(null);
  const dispatch = useDispatch();
  const store = useStore<RootState>();

  const connect = () => {
    const ws = new WebSocket(webSocketUrl);
    wsRef.current = ws;
    let keepAlive: ReturnType<typeof setInterval>;

    ws.onopen = () => {
      console.log("connected to " + webSocketUrl);
      // 재연결된 경우 서버에 내 세션을 다시 등록한다
      const { id, nickname } = store.getState().user;
      if (id) {
        ws.send(JSON.stringify({ event: 'login', memberId: id, nickname, data: '' }));
      }
      // 프록시의 유휴 연결 종료 방지 (서버는 test 이벤트를 그대로 되돌려준다)
      keepAlive = setInterval(() => {
        if (ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ event: 'test', data: '' }));
      }, 30000);
    }

    ws.onclose = error => {
      console.log("disconnect from " + webSocketUrl);
      console.log(error);
      clearInterval(keepAlive);
      // 로그아웃하거나 연결이 끊기면 서버가 소켓을 닫으므로 다시 연결한다
      setTimeout(connect, 1000);
    };

    ws.onerror = error => {
      console.log("connection error " + webSocketUrl);
      console.log(error);
    };

    ws.onmessage = (e) => {
      console.log(e);
      const content = JSON.parse(e.data);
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
        dispatch(gameActions.endSettle)
        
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
        dispatch(friendsActions.setMatchRequestPlayer(friend));
        dispatch(friendsActions.setMatchRequestRoomId(roomId));
        dispatch(friendsActions.setMatchRequestModalFlag(true));
      } else if (type === 'matchRefuse') {
        console.log('상대방이 도전을 거부하였습니다.');
      }
      else {
        console.log('그런 이벤트는 없습니다.')
      }
    }

  }

  if (!wsRef.current) connect();

  const value = useMemo(() => {
    const send = (data: any) => {
      const ws = wsRef.current;
      if (ws && ws.readyState === WebSocket.OPEN) {
        ws.send(JSON.stringify(data));
      } else {
        setTimeout(() => send(data), 200)
      }
    }
    return { send };
  }, []);

  return (
    <WebSocketContext.Provider value={value}>
      {children}
    </WebSocketContext.Provider>
  );
};