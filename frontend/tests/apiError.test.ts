import assert from 'node:assert/strict';
import test from 'node:test';

import { apiErrorMessage } from '../src/utils/apiError.ts';

test('서버가 알려준 이유를 쓰고, 없으면 기본 문구를 쓴다', () => {
  assert.equal(apiErrorMessage({ response: { data: { message: '이유' } } }, '기본'), '이유');
  for (const error of [undefined, new Error('Network Error'), { response: {} }, { response: { data: '<html>' } },
    { response: { data: { message: '' } } }]) assert.equal(apiErrorMessage(error, '기본'), '기본');
});
