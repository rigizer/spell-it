import { MediaRecorder, register } from 'extendable-media-recorder';
import { connect } from 'extendable-media-recorder-wav-encoder';

let encoder: Promise<void> | null = null;

// 브라우저의 MediaRecorder 는 WAV 를 지원하지 않아 변환기를 한 번 등록해야 한다
const registerEncoder = () => {
  encoder ??= connect()
    .then(register)
    .catch((error) => {
      encoder = null;
      throw error;
    });
  return encoder;
};

export type WavRecording = {
  stop: () => Promise<Blob>;
  cancel: () => void;
};

export const startWavRecording = async (): Promise<WavRecording> => {
  await registerEncoder();
  // 자동 음량 조절은 작은 소리도 외침처럼 키우므로 끈다
  const stream = await navigator.mediaDevices.getUserMedia({ audio: { autoGainControl: false } });
  const release = () => stream.getTracks().forEach((track) => track.stop());
  try {
    const recorder = new MediaRecorder(stream, { mimeType: 'audio/wav' });
    const chunks: Blob[] = [];
    const stopped = new Promise<Blob>((resolve, reject) => {
      recorder.ondataavailable = (event) => chunks.push(event.data);
      recorder.onstop = () => resolve(new Blob(chunks, { type: 'audio/wav' }));
      recorder.onerror = () => reject(new Error('녹음 실패'));
    });
    stopped.catch(() => {}); // 취소한 녹음의 오류는 무시한다
    recorder.start();
    return {
      stop: () => {
        recorder.stop();
        return stopped.finally(release);
      },
      cancel: () => {
        if (recorder.state !== 'inactive') recorder.stop();
        release();
      },
    };
  } catch (error) {
    release();
    throw error;
  }
};
