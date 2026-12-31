import { useEffect } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { useNavigate } from 'react-router';

import { RootState } from '@/store';
import { noticeActions } from '@/store/notice';
import friendStyle from '@/components/Friend/Friend.module.css';
import Dialog from './Dialog';

// 게임이나 로그인이 중단됐을 때 화면을 옮기고 이유를 알린다. 요청의 결과처럼 화면을 옮기지 않는 안내도 띄운다
const Notice = () => {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const notice = useSelector((state: RootState) => state.notice.current);

  useEffect(() => {
    if (notice?.to) navigate(notice.to, { replace: true });
  }, [notice]);

  if (!notice) return null;
  return (
    <Dialog message={notice.message}>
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
