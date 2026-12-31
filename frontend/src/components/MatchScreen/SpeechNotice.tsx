import type { SpeechWarning } from '@/utils/speech';
import style from './Guide.module.css';

type Props = {
  warning: SpeechWarning;
  onHome: () => void;
  onContinue: () => void;
};

/** 음성 인식이 안 될 브라우저라고 매칭 전에 알린다 */
const SpeechNotice = ({ warning, onHome, onContinue }: Props) => (
  <div className={`${style.cover} ${style.notice}`} role="alertdialog" aria-labelledby="speech-title" aria-describedby="speech-message">
    <div id="speech-title" className={style.title}>{warning.title}</div>
    <p id="speech-message" className={style.message}>{warning.message}</p>
    <div className={style.buttons}>
      <button type="button" className={style.button} onClick={onHome}>홈으로</button>
      <button type="button" className={style.button} onClick={onContinue}>그래도 하기</button>
    </div>
  </div>
);

export default SpeechNotice;
