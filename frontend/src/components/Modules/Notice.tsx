import { useEffect } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { useNavigate } from 'react-router';

import { RootState } from '@/store';
import { noticeActions } from '@/store/notice';
import friendStyle from '@/components/Friend/Friend.module.css';
import Dialog from './Dialog';
import './Lobby.css';

// 게임이나 로그인이 중단됐을 때 화면을 옮기고 이유를 알린다
const Notice = () => {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const notice = useSelector((state: RootState) => state.notice.current);

  useEffect(() => {
    if (notice) navigate(notice.to, { replace: true });
  }, [notice]);

  if (!notice) return null;
  return (
    <Dialog message={notice.message} isLobby>
      <button
        type="button"
        className={`${friendStyle.btn} ${friendStyle.accept}`}
        onClick={() => dispatch(noticeActions.close())}
      >
        확인
      </button>
    </Dialog>
  );
};

export default Notice;
