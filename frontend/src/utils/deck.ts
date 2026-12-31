type Card = { id: number };

export const MAX_DECK_SIZE = 5;

/** 덱과 카드 목록은 따로 받아 온 객체이므로 id 로 비교한다. 덱에 없으면 -1 */
export const indexInDeck = (deck: Card[], card: Card) => deck.findIndex(({ id }) => id === card.id);

/** 같은 카드는 앞의 한 장만 남긴다. 예전에 겹쳐 저장된 덱도 한 번 고치면 저장할 수 있는 덱이 된다 */
export const uniqueCards = <T extends Card>(deck: T[]) =>
  deck.filter((card, index) => indexInDeck(deck, card) === index);
