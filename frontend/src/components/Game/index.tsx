import { useContext, useEffect } from 'react';
import { useDispatch, useSelector, useStore } from 'react-redux';
import { useNavigate } from 'react-router';

import { RootState } from '@/store';
import { resetMatch } from '@/store/match';
import { WebSocketContext } from '@/store/websocket';

import Ready from './Ready'
import Attack from './Attack';
import Defense from './Defense';
// import Settle from './Settle';
import Settle from './Settle/Settle';
import Result from '@/components/Game/Result/Result';
import OpenViduVideo from '@/components/Game/OpenVidu/OpenVidu'

import { OPENVIDU_ENABLED } from '@/utils/config'

import './index.css'

const Game = () => {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const store = useStore<RootState>();
  const { send } = useContext(WebSocketContext);

  useEffect(() => {
    // 새로고침이나 뒤로 가기로 들어오면 진행 중인 게임이 없다
    if (!store.getState().matching.connected) navigate('/home', { replace: true });
    // 게임이 끝나기 전에 화면을 벗어나면 상대에게 알린다
    return () => {
      const { matching, room } = store.getState();
      if (!matching.connected) return;
      send({ event: 'leaveMatch', roomId: room.roomId, data: '' });
      dispatch(resetMatch());
    };
  }, []);

  const game = useSelector((state: RootState) => state.game.game)
  const readyTurn = useSelector((state: RootState) => state.game.readyTurn)
  const attackTurn = useSelector((state: RootState) => state.game.attackTurn)
  const comboTurn = useSelector((state: RootState) => state.game.comboTurn)
  const defenseTurn = useSelector((state: RootState) => state.game.defenseTurn)
  const settleTurn = useSelector((state: RootState) => state.game.settleTurn)
  const resultTurn = useSelector((state: RootState) => state.game.resultTurn)
  

  console.log('game: ', game)
  console.log('readyTurn: ', readyTurn)
  console.log('attackTurn: ', attackTurn)
  console.log('comboTurn: ', comboTurn)
  console.log('defenseTurn: ', defenseTurn)
  console.log('settleTurn: ', settleTurn)
  console.log('resultTurn: ', resultTurn)
  return (
    <div>
      {OPENVIDU_ENABLED && <OpenViduVideo />}
      {readyTurn && <Ready />}
      {attackTurn && <Attack />}
      {defenseTurn && <Defense />}
      {/* {resultTurn && <Settle />}
      {settleTurn && <Result />} */}
      {settleTurn && <Settle />}
      {resultTurn && <Result />}
    </div>
  )
}
export default Game;