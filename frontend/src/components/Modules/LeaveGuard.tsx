import { useEffect, useRef, useState } from 'react';
import { useSelector } from 'react-redux';
import { useLocation, useNavigate } from 'react-router';

import { RootState } from '@/store';
import friendStyle from '@/components/Friend/Friend.module.css';
import Dialog from './Dialog';
import style from './Modules.module.css';

// 대전 중에 나가면 패배로 기록되므로 먼저 확인한다
const LeaveGuard = () => {
  const navigate = useNavigate();
  const isPlaying = useSelector((state: RootState) => state.matching.connected);
  const [asking, setAsking] = useState(false);

  // 뒤로 가기를 취소할 때 되돌릴 현재 화면
  const location = useLocation();
  const current = useRef({ state: null as unknown, url: '' });
  useEffect(() => {
    current.current = { state: window.history.state, url: window.location.href };
  }, [location]);

  useEffect(() => {
    if (!isPlaying) return;

    // 새로고침, 탭 닫기
    const confirmUnload = (e: BeforeUnloadEvent) => e.preventDefault();

    // 뒤로 가기: 라우터가 처리하기 전에 원래 주소로 되돌리고 물어본다
    const confirmBack = (e: PopStateEvent) => {
      e.stopImmediatePropagation();
      window.history.pushState(current.current.state, '', current.current.url);
      setAsking(true);
    };

    window.addEventListener('beforeunload', confirmUnload);
    window.addEventListener('popstate', confirmBack, { capture: true });
    return () => {
      window.removeEventListener('beforeunload', confirmUnload);
      window.removeEventListener('popstate', confirmBack, { capture: true });
      setAsking(false);
    };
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
