import assert from 'node:assert/strict';
import test from 'node:test';

import { indexInDeck, uniqueCards } from '../src/utils/deck.ts';

const cards = (...ids: number[]) => ids.map((id) => ({ id }));

test('다른 요청으로 받아 온 객체여도 같은 카드를 찾는다', () => {
  const deck = cards(3, 1, 2);
  assert.equal(indexInDeck(deck, { id: 1 }), 1);
  assert.equal(indexInDeck(deck, { id: 4 }), -1);
  assert.equal(indexInDeck([], { id: 1 }), -1);
});

test('겹친 카드는 순서를 바꾸지 않고 앞의 한 장만 남긴다', () => {
  assert.deepEqual(uniqueCards(cards(6, 1, 6, 6, 2)), cards(6, 1, 2));
  assert.deepEqual(uniqueCards(cards(6, 6, 1, 1)), cards(6, 1));
  assert.deepEqual(uniqueCards(cards(5, 4, 3)), cards(5, 4, 3));
  assert.deepEqual(uniqueCards([]), []);
});
