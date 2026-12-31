import { useSyncExternalStore } from 'react';

import style from './Guide.module.css';

// 터치 화면이 있는 노트북은 기본 입력이 마우스라 해당하지 않는다
const portrait = window.matchMedia('(orientation: portrait) and (pointer: coarse)');

const subscribe = (onChange: () => void) => {
  portrait.addEventListener('change', onChange);
  return () => portrait.removeEventListener('change', onChange);
};

/** 휴대폰이나 태블릿을 세로로 들고 있는지 */
export const usePortrait = () => useSyncExternalStore(subscribe, () => portrait.matches);

type Props = { isPlaying: boolean; onHome?: () => void };

const RotatePrompt = ({ isPlaying, onHome }: Props) => {
  if (!usePortrait()) return null;
  return (
    <div className={`${style.cover} ${style.rotate}`} role="alert">
      <div className={style.device} aria-hidden="true"></div>
      <div className={style.title}>화면을 옆으로 돌려 주세요</div>
      <p className={style.message}>
        {isPlaying
          ? '대전은 계속 진행되고 있어요.\n'
          : '대전은 가로 화면에서 할 수 있어요.\n'}
        화면이 돌아가지 않으면 회전 잠금을 풀고, 화면을 나눠 쓰고 있다면 전체 화면으로 바꿔 주세요.
      </p>
      {onHome && (
        <div className={style.buttons}>
          <button type="button" className={style.button} onClick={onHome}>홈으로</button>
        </div>
      )}
    </div>
  );
};

export default RotatePrompt;
