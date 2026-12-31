import { useEffect, useRef, type ReactNode } from 'react';

import friendStyle from '@/components/Friend/Friend.module.css';
import modalFrame from '@/assets/ui/addFriendModalBodyFrame.svg';
import './Lobby.css';
import style from './Modules.module.css';

type Props = {
  message: string,
  children: ReactNode, // 버튼
};

const Dialog = ({ message, children }: Props) => {
  const dialogRef = useRef<HTMLDivElement>(null);

  // 스페이스바를 연타하는 중에 떠도 바로 닫히지 않도록 버튼이 아니라 창에 포커스를 둔다
  useEffect(() => {
    const previous = document.activeElement;
    dialogRef.current?.focus();
    return () => {
      if (previous instanceof HTMLElement) previous.focus();
    };
  }, []);

  return (
    <div
      className={`modalBg ${style.dialog} lobby-modal visible-area`}
      role="alertdialog"
      aria-modal="true"
      aria-labelledby="dialog-message"
      tabIndex={-1}
      ref={dialogRef}
    >
      <div className={`${friendStyle.addFriendModalBody} lobby-frame`}>
        <img src={modalFrame} alt=""></img>
        <div className={friendStyle.matchRequestModalBody}>
          <div id="dialog-message" className={style.dialogMessage}>{message}</div>
          <div className={friendStyle.modalResponseBtnDiv}>{children}</div>
        </div>
      </div>
    </div>
  );
};

export default Dialog;
