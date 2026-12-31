import assert from 'node:assert/strict';
import test from 'node:test';

import { tokenExpiresAt } from '../src/utils/token.ts';

const jwt = (payload: object) =>
  `header.${Buffer.from(JSON.stringify(payload)).toString('base64url')}.signature`;

test('JWT 의 만료 시각을 밀리초로 읽는다', () => {
  assert.equal(tokenExpiresAt(jwt({ sub: '1', auth: 'ROLE_USER?>~', exp: 1700000000 })), 1700000000000);
});

test('읽을 수 없는 토큰은 이미 만료된 것으로 본다', () => {
  for (const token of ['', 'abc', 'a.b.c', jwt({ sub: '1' })]) assert.equal(tokenExpiresAt(token), 0);
});
