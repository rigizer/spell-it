import { useContext, useEffect, useRef, useState } from "react"
import { useDispatch, useSelector, useStore } from "react-redux"
import { useNavigate } from "react-router";

import { WebSocketContext } from '@/store/websocket'
import { MusicContext } from '@/store/music';
import { RootState } from "@/store/";
// import { matchingActions } from "@/store/matching";

import './index.css'
import Versus from "./Versus"
import Loading from "./Loading"
import { friendsActions } from '../../store/friends';
import { resetMatch } from '@/store/match';
import MatchScreen, { MatchStage } from '@/components/MatchScreen';
import { usePortrait } from '@/components/MatchScreen/RotatePrompt';
import SpeechNotice from '@/components/MatchScreen/SpeechNotice';
import { getDevice } from '@/utils/device';
import { getSpeechWarning } from '@/utils/speech';

// 음성 인식 안내는 한 번 확인하면 다시 묻지 않는다
let isWarningRead = false;


const Matching = () => {
  const navigate = useNavigate();
  const dispatch = useDispatch();
  const store = useStore<RootState>();

  const { send } = useContext(WebSocketContext);

  const connected = useSelector((state: RootState) => state.matching.connected);
  const memberId = useSelector((state: RootState) => state.user.id);
	const me = useSelector((state: RootState) => state.user);
  const friend = useSelector((state: RootState) => state.friends.matchRequestPlayer)
	const roomId = useSelector((state: RootState) => state.friends.matchRequestRoomId);
  const isFriendMatch = useSelector((state: RootState) => state.friends.isFriendMatch);
  const isFriendMatchRequesting = useSelector((state: RootState) => state.friends.isFriendMatchRequesting);

  const { setMusic } = useContext(MusicContext);
  useEffect(() => {
    setMusic("battle");
  }, [])
  const [warning, setWarning] = useState(() => (isWarningRead ? null : getSpeechWarning(
    getDevice(),
    !!(window.SpeechRecognition || window.webkitSpeechRecognition),
  )));

  // 안내를 확인하고 화면을 가로로 돌린 뒤에 상대를 찾는다. 시작한 뒤에는 화면을 돌려도 다시 시작하지 않는다
  const isPortrait = usePortrait();
  // 대전을 신청한 쪽은 이미 요청을 보냈으므로 기다리기만 한다
  const canStart = (!warning && !isPortrait) || isFriendMatchRequesting;
  const isStarted = useRef(false);
  useEffect(() => {
    if (!canStart || isStarted.current) return;
    isStarted.current = true;
    console.log(memberId)
    if (isFriendMatch) {
      send({
        event: 'matchResponse',
        memberId: me.id,
        roomId: roomId,
        data: {
          otherId: friend?.id,
          response: true
        }
      })
      dispatch(friendsActions.setIsFriendMatch(false));
      dispatch(friendsActions.setMatchRequestPlayer(null));
    } else if(!isFriendMatchRequesting) {
      send({
        event: 'matchStart',
        memberId: memberId,
        data: ''
      })
    } else {
      dispatch(friendsActions.setIsFriendMatchRequesting(false));
    }
  }, [canStart]);

  useEffect(() => {
    // 게임으로 넘어가지 않고 화면을 벗어나면 대기열, 초대, 방에서 나간다
    return () => {
      const { game, matching, room, friends } = store.getState();
      if (game.readyTurn) return;
      // 수락한 뒤 안내에서 돌아갔으면 기다리는 친구에게 거절로 알린다
      if (friends.isFriendMatch) {
        send({
          event: 'matchResponse',
          memberId: me.id,
          roomId: 0,
          data: { otherId: friends.matchRequestPlayer?.id, response: false },
        });
        dispatch(friendsActions.setIsFriendMatch(false));
        dispatch(friendsActions.setMatchRequestPlayer(null));
      }
      send({ event: 'leaveMatch', roomId: matching.connected ? room.roomId : 0, data: '' });
      dispatch(resetMatch());
    }
  }, []);

  
  const readyTurn = useSelector((state: RootState) => state.game.readyTurn)
  console.log('roomId', roomId)
  console.log('memberId', memberId)
  // p1, p2 모두 동전 던지기가 끝났을 때 store의 game 업뎃
  useEffect(() => {
    console.log('toReady에 실행되는 useEffect')
    if(readyTurn) {
      console.log('readyTurn 시작이야')
      // 뒤로 가기를 누르면 다시 매칭되지 않고 홈으로 간다
      navigate(`/game/${roomId}`, { replace: true })
    }
  }, [readyTurn, navigate]);

  const goHome = () => navigate('/home', { replace: true });

  return (
    <MatchScreen isPlaying={connected} onHome={connected ? undefined : goHome}>
      <MatchStage>
        { !connected && <Loading/> }
        { connected && <Versus/> }
      </MatchStage>
      {warning && !connected && (
        <SpeechNotice
          warning={warning}
          onHome={goHome}
          onContinue={() => {
            isWarningRead = true;
            setWarning(null);
          }}
        />
      )}
    </MatchScreen>
  )
  }
  export default Matching