// 상대방과의 1:1 음성 연결. 서버(voiceSignal)는 아래 메시지를 상대에게 그대로 전달만 한다.
type Signal = { from: string; to?: string } & (
  | { type: 'hello' }
  | { type: 'bye' }
  | { type: 'description'; description: RTCSessionDescriptionInit }
  | { type: 'candidate'; candidate: RTCIceCandidateInit }
);

export type VoiceStatus = 'waiting' | 'connecting' | 'connected' | 'failed';

export type VoiceCredentials = {
  host: string | null; // 없으면 접속한 사이트와 같은 호스트
  port: number;
  username: string;
  credential: string;
};

type Options = {
  credentials: VoiceCredentials;
  microphone: MediaStreamTrack;
  isOfferer: boolean; // 연결 요청이 겹치지 않게 한쪽만 제안한다
  send: (signal: object) => void;
  onTrack: (stream: MediaStream) => void;
  onStatus: (status: VoiceStatus) => void;
};

const CONNECT_TIMEOUT = 20000;
const MAX_RESTARTS = 3;

export const createVoiceChat = ({ credentials, microphone, isOfferer, send, onTrack, onStatus }: Options) => {
  // 음성 채팅을 켤 때마다 바뀌는 값. 이전 연결의 늦은 메시지를 구분한다
  const id = crypto.randomUUID();
  let peerId: string | null = null;
  let connection: RTCPeerConnection | null = null;
  let pendingCandidates: RTCIceCandidateInit[] = [];
  let restarts = 0;
  let timeout: ReturnType<typeof setTimeout> | undefined;
  let sending = false;
  let closed = false;

  microphone.enabled = false;

  const { host, port, username, credential } = credentials;
  const server = `turn:${host ?? window.location.hostname}:${port}`;
  const configuration: RTCConfiguration = {
    iceServers: [{ urls: [`${server}?transport=udp`, `${server}?transport=tcp`], username, credential }],
    iceTransportPolicy: 'relay', // 서로의 IP 주소를 알 수 없게 항상 중계 서버를 거친다
  };

  // 내 차례가 아니면 무음 대신 아무것도 보내지 않는다
  const applySending = async () => {
    microphone.enabled = sending;
    await connection?.getTransceivers()[0]?.sender.replaceTrack(sending ? microphone : null);
  };

  const disconnect = () => {
    clearTimeout(timeout);
    connection?.close();
    connection = null;
    pendingCandidates = [];
  };

  const offer = async (pc: RTCPeerConnection, options?: RTCOfferOptions) => {
    await pc.setLocalDescription(await pc.createOffer(options));
    send({ from: id, to: peerId, type: 'description', description: pc.localDescription });
  };

  const expectConnected = () => {
    clearTimeout(timeout);
    timeout = setTimeout(() => onStatus('failed'), CONNECT_TIMEOUT);
  };

  const connect = async () => {
    disconnect();
    restarts = 0;
    onStatus('connecting');
    expectConnected();
    const pc = new RTCPeerConnection(configuration);
    connection = pc;
    pc.onicecandidate = ({ candidate }) => {
      if (candidate) send({ from: id, to: peerId, type: 'candidate', candidate });
    };
    pc.ontrack = ({ track }) => onTrack(new MediaStream([track]));
    pc.onconnectionstatechange = () => {
      if (pc !== connection) return;
      if (pc.connectionState === 'connected') {
        clearTimeout(timeout);
        restarts = 0;
        onStatus('connected');
      } else if (pc.connectionState === 'disconnected') {
        onStatus('connecting');
      } else if (pc.connectionState === 'failed') {
        if (isOfferer && restarts < MAX_RESTARTS) {
          restarts += 1;
          onStatus('connecting');
          expectConnected();
          run(() => offer(pc, { iceRestart: true }));
        } else {
          onStatus('failed');
        }
      }
    };
    if (isOfferer) {
      pc.addTransceiver('audio', { direction: 'sendrecv' });
      await applySending();
      await offer(pc);
    }
  };

  const receive = async (signal: Signal) => {
    if (signal.type === 'hello') {
      const isNew = signal.from !== peerId;
      peerId = signal.from;
      if (signal.to !== id) send({ from: id, to: peerId, type: 'hello' });
      if (isNew) await connect();
      return;
    }
    if (signal.from !== peerId || (signal.type !== 'bye' && signal.to !== id)) return;
    if (signal.type === 'bye') {
      peerId = null;
      disconnect();
      onStatus('waiting');
      return;
    }
    const pc = connection;
    if (!pc) return;
    if (signal.type === 'candidate') {
      if (pc.remoteDescription) await pc.addIceCandidate(signal.candidate);
      else pendingCandidates.push(signal.candidate);
      return;
    }
    await pc.setRemoteDescription(signal.description);
    if (signal.description.type === 'offer') {
      pc.getTransceivers()[0].direction = 'sendrecv';
      await applySending();
      await pc.setLocalDescription();
      send({ from: id, to: peerId, type: 'description', description: pc.localDescription });
    }
    for (const candidate of pendingCandidates.splice(0)) await pc.addIceCandidate(candidate);
  };

  // 연결 과정은 순서대로 하나씩 처리한다
  let queue = Promise.resolve();
  const run = (task: () => Promise<void>) => {
    queue = queue
      .then(() => (closed ? undefined : task()))
      .catch((error) => {
        if (closed) return;
        console.warn('음성 연결 오류', error);
        onStatus('failed');
      });
  };

  onStatus('waiting');
  send({ from: id, type: 'hello' });

  return {
    receive: (signal: Signal) => run(() => receive(signal)),
    setSending(value: boolean) {
      sending = value;
      microphone.enabled = value; // 끌 때는 기다리지 않고 바로 막는다
      run(applySending);
    },
    close() {
      closed = true;
      send({ from: id, type: 'bye' });
      disconnect();
      microphone.stop();
    },
  };
};

export type VoiceChat = ReturnType<typeof createVoiceChat>;
