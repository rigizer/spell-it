import { useEffect } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { useNavigate } from 'react-router';

import { RootState } from '@/store';
import { noticeActions } from '@/store/notice';
import friendStyle from '@/components/Friend/Friend.module.css';
import modalFrame from '@/assets/ui/addFriendModalBodyFrame.svg';
import style from './Modules.module.css';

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
    <div className={`modalBg ${style.notice}`} role="alertdialog" aria-modal="true" aria-labelledby="notice-message">
      <div className={friendStyle.addFriendModalBody}>
        <img src={modalFrame} alt=""></img>
        <div className={friendStyle.matchRequestModalBody}>
          <div id="notice-message" className={style.noticeMessage}>{notice.message}</div>
          <button
            type="button"
            autoFocus
            className={`${friendStyle.btn} ${friendStyle.accept}`}
            onClick={() => dispatch(noticeActions.close())}
          >
            확인
          </button>
        </div>
      </div>
    </div>
  );
};

export default Notice;
