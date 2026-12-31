import { createListenerMiddleware, isAnyOf } from '@reduxjs/toolkit';

import API from '@/utils/API';
import { apiErrorMessage } from '@/utils/apiError';
import { SessionExpiredError } from '@/utils/auth';
import { createLatestSaver } from '@/utils/latestSaver';
import { DeckType } from '@/utils/Types';
import { noticeActions } from './notice';
import { userActions, userInitialType } from './user';

const listener = createListenerMiddleware<{ user: userInitialType }>();
const authorized = () => ({ headers: { Authorization: `Bearer ${sessionStorage.getItem('token')}` } });

let savedDeck: DeckType[] = []; // 서버에 마지막으로 저장된 덱
let notify = (_: string) => {};
let restore = async () => {};

const saver = createLatestSaver<DeckType[]>(
  async (deck) => {
    await API.post('member/deck', deck.map(({ id }) => ({ id })), authorized());
    savedDeck = deck;
  },
  (error) => {
    // 로그아웃했거나 다시 로그인해야 하면 덱 화면을 벗어난다
    if (error instanceof SessionExpiredError || !sessionStorage.getItem('token')) return;
    notify(apiErrorMessage(error, '덱을 저장하지 못했습니다.\n잠시 후 다시 시도해 주세요.'));
    restore();
  },
);

// 카드를 고르거나 뺄 때마다 덱 전체를 저장한다
listener.startListening({
  matcher: isAnyOf(userActions.addCard, userActions.removeCard),
  effect: (_, { getState, getOriginalState, dispatch }) => {
    const { id, deck } = getState().user;
    if (saver.isIdle()) savedDeck = getOriginalState().user.deck;
    notify = (message) => dispatch(noticeActions.show({ message }));
    // 저장하지 못했으면 화면의 덱을 실제로 대전에서 쓰는 덱으로 되돌린다
    restore = async () => {
      const before = savedDeck;
      const saved = await API.get<DeckType[]>('member/deck', authorized()).then(({ data }) => data, () => before);
      if (saver.isIdle() && getState().user.id === id) dispatch(userActions.setDeck(saved));
    };
    saver.push(deck);
  },
});
listener.startListening({ actionCreator: userActions.logout, effect: () => saver.cancel() });

export const deckSaver = listener.middleware;
