import { useEffect, useRef, useState } from 'react';

import { assetImage } from '@/utils/assets';
import '@/components/Modules/Lobby.css';
import './CardView.css';

type Props = {
  card: { code: string, title: string, spell: string },
  action?: { label: string, onClick?: () => void }, // onClick 이 없으면 누를 수 없다
  onClose: () => void,
};

/** 마우스를 올려 카드를 뒤집을 수 없는 터치 화면에서 카드를 크게 보여준다 */
const CardView = ({ card, action, onClose }: Props) => {
  const [isBack, setIsBack] = useState(false);
  const dialogRef = useRef<HTMLDivElement>(null);
  useEffect(() => dialogRef.current?.focus(), []);

  return (
    <div
      className="card-view"
      role="dialog"
      aria-modal="true"
      aria-label={card.title}
      tabIndex={-1}
      ref={dialogRef}
      onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}
      onKeyDown={(e) => { if (e.key === 'Escape') onClose(); }}
    >
      <button type="button" className="plain-btn card-view-faces" aria-label="카드 뒤집기" onClick={() => setIsBack(!isBack)}>
        <img className={isBack ? 'card-view-hidden' : ''} src={assetImage(`card/front/${card.code}.png`)} alt={card.title} />
        <img className={isBack ? '' : 'card-view-hidden'} src={assetImage(`card/back/${card.code}.png`)} alt={card.spell} />
      </button>
      <div className="card-view-hint">카드를 누르면 뒤집힙니다</div>
      <div className="card-view-buttons">
        <button type="button" className="card-view-btn" onClick={onClose}>닫기</button>
        {action && (
          <button type="button" className="card-view-btn card-view-main" disabled={!action.onClick} onClick={action.onClick}>
            {action.label}
          </button>
        )}
      </div>
    </div>
  );
};

export default CardView;
