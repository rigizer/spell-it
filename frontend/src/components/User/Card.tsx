import './Card.css'
import { assetImage } from '@/utils/assets';
import { useNoHover } from '@/utils/pointer';

interface Props {
  card: string
};

const Card: React.FC<Props> = ({card}) => {
  // 마우스를 올려야 뒤집히므로, 올릴 수 없는 기기에서는 뒷면을 받지 않는다 (CardView 에서 보여준다)
  const noHover = useNoHover();
  
  return (
    <div className="flip-container">
      <div className="flip-inner-container">
        <div className="flip-front">
          <img src={assetImage(`card/front/${card}.png`)} alt="" loading="lazy"/>
        </div>
        {!noHover && <div className="flip-back">
          <img src={assetImage(`card/back/${card}.png`)} alt="" loading="lazy"/>
        </div>}
      </div>
    </div>
  )
};

export default Card;
