import { useEffect, useLayoutEffect, useRef, type ReactNode } from 'react';

import { isMobile } from '@/utils/device';
import { unlockEffects } from '@/utils/effectSound';
import { keepScreenOn, lockGestures } from '@/utils/matchScreen';
import { applyStage } from '@/utils/stage';
import RotatePrompt from './RotatePrompt';
import './index.css';

type Props = {
  children: ReactNode;
  isPlaying: boolean; // 상대가 정해져 대전이 진행되는 동안
  stayAwake?: boolean;
  onHome?: () => void; // 회전 안내에서 돌아갈 수 있을 때만
};

/** 매칭부터 결과까지의 화면 틀. 화면을 돌려도 안의 내용은 다시 만들지 않고 배율만 바꾼다 */
const MatchScreen = ({ children, isPlaying, stayAwake = true, onHome }: Props) => {
  const shellRef = useRef<HTMLDivElement>(null);

  useLayoutEffect(() => {
    const shell = shellRef.current!;
    applyStage(shell);
    const observer = new ResizeObserver(() => applyStage(shell));
    observer.observe(shell);
    return () => observer.disconnect();
  }, []);

  useEffect(() => {
    if (!isMobile()) return;
    unlockEffects();
    return lockGestures();
  }, []);

  useEffect(() => {
    if (stayAwake && isMobile()) return keepScreenOn();
  }, [stayAwake]);

  return (
    <div className="match-shell" ref={shellRef}>
      {children}
      <RotatePrompt isPlaying={isPlaying} onHome={onHome} />
    </div>
  );
};

/** PC 배치를 화면 크기에 맞게 줄이는 부분. 3D 화면(Canvas)은 스스로 크기를 맞추므로 넣지 않는다 */
export const MatchStage = ({ children }: { children: ReactNode }) => (
  <div className="match-stage">{children}</div>
);

export default MatchScreen;
