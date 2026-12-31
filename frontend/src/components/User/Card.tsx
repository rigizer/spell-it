import './Card.css'
import { assetImage } from '@/utils/assets';

interface Props {
  card: string
};

const Card: React.FC<Props> = ({card}) => {
  
  return (
    <div className="flip-container">
      <div className="flip-inner-container">
        <div className="flip-front">
          <img src={assetImage(`card/front/${card}.png`)} alt="f"/>
        </div>
        <div className="flip-back">
          <img src={assetImage(`card/back/${card}.png`)} alt="b"/>
        </div>
      </div>
    </div>
  )
};

export default Card;