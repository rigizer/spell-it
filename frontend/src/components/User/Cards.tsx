import { Sound } from '@/store/music';
import { isTouched, pressable } from '@/utils/pointer';
import Card from './Card'
import style from './index.module.css'

interface CardType {
  attribute: number;
  code: string;
  cost: number;
  damage: number;
  id: number;
  spell: string;
  title: string;
}
interface PropsType {
  cards: Array<CardType>;
  selectCard: (res: CardType) => void;
  viewCard: (res: CardType) => void;
}

const Cards = ({cards, selectCard, viewCard}: PropsType) => {
  const { cardFlip, cardFlipOpt } = Sound();

  return (
    <div className={`${style.cardItems}`}>
      { cards.map((card: CardType) => (
        <div
          key={card.id}
          {...pressable(() => isTouched() ? viewCard(card) : selectCard(card))}
          aria-label={card.title}
          className={`${style.cardContainer}`}
          onMouseEnter={() => cardFlip()}
          onMouseLeave={() => cardFlipOpt.stop()}
        >
          <Card card={card.code}/>
        </div>
      ))}
    </div>
  );
};

export default Cards;
