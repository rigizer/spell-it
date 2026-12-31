import { useContext, useEffect, useRef, useState, type MouseEvent } from 'react';
import { useSelector } from 'react-redux';

import { RootState } from '@/store';
import { WebSocketContext } from '@/store/websocket';
import API from '@/utils/API';
import { getAccessToken } from '@/utils/auth';
import { isMobile } from '@/utils/device';
import { createVoiceChat, type VoiceChat, type VoiceCredentials, type VoiceStatus } from '@/utils/voiceChat';

import style from './index.module.css';

type Status = 'off' | 'denied' | VoiceStatus;

const STATUS_TEXT: Record<Status, string> = {
  off: '켜면 내 공격 차례에 목소리가 전달돼요',
  denied: '마이크를 사용할 수 없어요',
  waiting: '상대방이 켜면 연결돼요',
  connecting: '연결하는 중이에요',
  connected: '연결됨 · 내 공격 차례에 전달돼요',
  failed: '음성 채팅에 연결하지 못했어요',
};

// 휴대폰과 태블릿에서는 음성 인식과 음성 채팅이 마이크를 함께 쓸 수 없다
const isSupported = !isMobile()
  && 'RTCPeerConnection' in window
  && !!navigator.mediaDevices?.getUserMedia;

/** 대전 상대와의 음성 채팅. 어떤 이유로 실패해도 게임에는 영향을 주지 않는다 */
const Voice = () => {
  const { send, onVoiceSignal } = useContext(WebSocketContext);
  const roomId = useSelector((state: RootState) => state.room.roomId);
  const isFirst = useSelector((state: RootState) => state.player.p1?.isFirst);
  // 방어 중에는 마이크 소리의 크기를 재므로, 상대에게 들리는 소리는 공격 차례에만 보낸다
  const readyTurn = useSelector(({ game }: RootState) => game.readyTurn);
  const isMyTurn = useSelector(({ game }: RootState) =>
    game.attackTurn && game.attackCheck && !!game.attacks[game.idx]?.isMine);

  const [credentials, setCredentials] = useState<VoiceCredentials | null>(null);
  const [status, setStatus] = useState<Status>('off');
  const [isMuted, setIsMuted] = useState(false);
  const [isPeerWaiting, setIsPeerWaiting] = useState(false);
  const [isStarting, setIsStarting] = useState(false);
  const chatRef = useRef<VoiceChat | null>(null);
  const audioRef = useRef<HTMLAudioElement>(null);
  const isMounted = useRef(true);

  const stop = () => {
    chatRef.current?.close();
    chatRef.current = null;
    if (audioRef.current) audioRef.current.srcObject = null;
  };

  useEffect(() => {
    isMounted.current = true;
    if (isSupported) {
      API.get('voice/credentials', { headers: { Authorization: `Bearer ${getAccessToken()}` } })
        .then(({ data }) => {
          if (isMounted.current && data.enabled) setCredentials(data);
        })
        .catch((error) => console.log('음성 채팅을 사용할 수 없음', error.message));
    }
    const unsubscribe = onVoiceSignal((signal: any) => {
      if (signal?.type === 'hello') setIsPeerWaiting(true);
      if (signal?.type === 'bye') setIsPeerWaiting(false);
      chatRef.current?.receive(signal);
    });
    return () => {
      isMounted.current = false;
      unsubscribe();
      stop();
    };
  }, []);

  const isOn = status !== 'off' && status !== 'denied';

  useEffect(() => {
    chatRef.current?.setSending(isMyTurn && !isMuted);
  }, [isMyTurn, isMuted, isOn]);

  const start = async () => {
    if (!credentials || isStarting) return;
    setIsStarting(true);
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      });
      const [microphone] = stream.getAudioTracks();
      if (!isMounted.current) {
        microphone.stop();
        return;
      }
      setIsMuted(false);
      chatRef.current = createVoiceChat({
        credentials,
        microphone,
        isOfferer: !!isFirst,
        send: (data) => send({ event: 'voiceSignal', roomId, data }),
        onTrack: (remote) => {
          if (!audioRef.current) return;
          audioRef.current.srcObject = remote;
          audioRef.current.play().catch((error) => console.log('음성 재생 실패', error));
        },
        onStatus: setStatus,
      });
    } catch (error) {
      console.log('마이크를 사용할 수 없음', error);
      if (isMounted.current) setStatus('denied');
    } finally {
      if (isMounted.current) setIsStarting(false);
    }
  };

  const toggle = () => {
    if (!isOn) {
      start();
      return;
    }
    stop();
    setStatus('off');
  };

  if (!credentials) return null;

  // 방어 게임의 스페이스바 입력이 버튼으로 가지 않도록 클릭해도 포커스를 옮기지 않는다
  const keepFocus = (e: MouseEvent) => e.preventDefault();

  let text = STATUS_TEXT[status];
  if (status === 'off' && isPeerWaiting) text = '상대방이 음성 채팅을 기다리고 있어요';
  if (status === 'connected' && isMuted) text = '연결됨 · 내 마이크가 꺼져 있어요';
  else if (status === 'connected' && isMyTurn) text = '내 목소리가 전달되고 있어요';

  return (
    <section className={`${style.voice} ${readyTurn ? style.ready : ''}`} aria-label="음성 채팅" onMouseDown={keepFocus}>
      <audio ref={audioRef} autoPlay></audio>
      <div className={style.status} role="status">{text}</div>
      <div className={style.buttons}>
        {isOn && (
          <button type="button" className={style.button} aria-pressed={isMuted} onClick={() => setIsMuted(!isMuted)}>
            내 마이크 {isMuted ? '켜기' : '끄기'}
          </button>
        )}
        <button type="button" className={style.button} aria-pressed={isOn} disabled={isStarting} onClick={toggle}>
          음성 채팅 {isOn ? '끄기' : '켜기'}
        </button>
      </div>
    </section>
  );
};

export default Voice;
