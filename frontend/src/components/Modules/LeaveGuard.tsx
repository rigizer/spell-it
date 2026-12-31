import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useSelector } from 'react-redux';
import { useLocation, useNavigate } from 'react-router';

import { RootState } from '@/store';
import friendStyle from '@/components/Friend/Friend.module.css';
import Dialog from './Dialog';
import style from './Modules.module.css';

// 대전 중에 나가면 패배로 기록되므로 먼저 확인한다
const LeaveGuard = () => {
  const navigate = useNavigate();
  const location = useLocation();
  // 매칭 화면에서 나가는 것은 패배가 아니다
  const isMatched = useSelector((state: RootState) => state.matching.connected);
  const isPlaying = isMatched && location.pathname.startsWith('/game/');
  const [asking, setAsking] = useState(false);

  // 뒤로 가기를 취소할 때 되돌릴 현재 화면. 대전 중이 아니면 null
  const current = useRef<{ state: unknown, url: string } | null>(null);
  useEffect(() => {
    current.current = isPlaying ? { state: window.history.state, url: window.location.href } : null;
    if (!isPlaying) setAsking(false);
  }, [isPlaying, location]);

  // 뒤로 가기: 원래 주소로 되돌리고 물어본다.
  // 라우터보다 먼저 받아야 하므로, 라우터가 이벤트를 등록하기 전인 첫 layout effect 에서 등록한다
  useLayoutEffect(() => {
    const confirmBack = (e: PopStateEvent) => {
      if (!current.current) return;
      e.stopImmediatePropagation();
      window.history.pushState(current.current.state, '', current.current.url);
      setAsking(true);
    };
    window.addEventListener('popstate', confirmBack, { capture: true });
    return () => window.removeEventListener('popstate', confirmBack, { capture: true });
  }, []);

  // 새로고침, 탭 닫기
  useEffect(() => {
    if (!isPlaying) return;
    const confirmUnload = (e: BeforeUnloadEvent) => e.preventDefault();
    window.addEventListener('beforeunload', confirmUnload);
    return () => window.removeEventListener('beforeunload', confirmUnload);
  }, [isPlaying]);

  if (!asking) return null;
  return (
    <Dialog message={'대전 중에 나가면\n패배로 기록됩니다. 나갈까요?'}>
      <button
        type="button"
        className={`${friendStyle.btn} ${friendStyle.refuseBtn} ${style.dialogBtn}`}
        onClick={() => navigate('/home', { replace: true })}
      >
        나가기
      </button>
      <button
        type="button"
        className={`${friendStyle.btn} ${friendStyle.accept} ${style.dialogBtn}`}
        onClick={() => setAsking(false)}
      >
        계속하기
      </button>
    </Dialog>
  );
};

export default LeaveGuard;
