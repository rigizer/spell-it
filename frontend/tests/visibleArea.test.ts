import assert from 'node:assert/strict';
import test from 'node:test';

import { keyboardVisibleArea } from '../src/utils/visibleArea.ts';

test('키보드가 뜨면 남은 영역을 알려준다', () => {
  assert.deepEqual(keyboardVisibleArea({ height: 430.4, offsetTop: 120, scale: 1 }, 844), { top: 120, height: 430 });
});

test('키보드가 없거나 주소창만 움직이거나 손가락으로 확대하면 무시한다', () => {
  assert.equal(keyboardVisibleArea({ height: 844, offsetTop: 0, scale: 1 }, 844), null);
  assert.equal(keyboardVisibleArea({ height: 788, offsetTop: 0, scale: 1 }, 844), null);
  assert.equal(keyboardVisibleArea({ height: 422, offsetTop: 100, scale: 2 }, 844), null);
});
