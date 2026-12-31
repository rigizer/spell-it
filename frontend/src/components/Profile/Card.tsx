import './Card.css'
import { assetImage } from '@/utils/assets';
import { useNoHover } from '@/utils/pointer';

interface Props {
  card: string
};

const Card: React.FC<Props> = ({card}) => {
  const noHover = useNoHover(); // 뒷면은 CardView 에서 보여준다

  return (
    <div className="flip-container-profile">
      <div className="flip-inner-container-profile">
        <div className="flip-front-profile">
          <img src={assetImage(`card/front/${card}.png`)} alt="" loading="lazy"/>
        </div>
        {!noHover && <div className="flip-back-profile">
          <img src={assetImage(`card/back/${card}.png`)} alt="" loading="lazy"/>
        </div>}
      </div>
    </div>
  )
};

export default Card;