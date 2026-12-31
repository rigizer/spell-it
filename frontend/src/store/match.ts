import { createAction } from '@reduxjs/toolkit';

/** 매칭이나 게임이 중단됐을 때 진행 상태를 한 번에 초기화한다 */
export const resetMatch = createAction('match/reset');
