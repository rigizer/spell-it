import assert from 'node:assert/strict';
import test from 'node:test';

import { blownTime, BLOW_DURATION, createTapFilter } from '../src/utils/defense.ts';

const secondsToSucceed = (fps: number) => {
  let blown = 0;
  let frames = 0;
  while (blown < BLOW_DURATION) {
    blown += blownTime(80, 1000 / fps);
    frames += 1;
  }
  return frames / fps;
};

test('바람은 화면 주사율과 상관없이 5초를 불어야 한다', () => {
  for (const fps of [20, 30, 60, 90, 120, 144]) {
    assert.ok(Math.abs(secondsToSucceed(fps) - 5) < 0.06, `${fps}Hz: ${secondsToSucceed(fps)}`);
  }
});

test('소리가 작거나 화면이 멈춘 시간은 세지 않는다', () => {
  assert.equal(blownTime(50, 16), 0);
  assert.equal(blownTime(80, 3000), 100);
});

test('번갈아 두드린 터치는 모두 센다', () => {
  const isNewTap = createTapFilter();
  assert.deepEqual([0, 100, 200, 290].map(isNewTap), [true, true, true, true]);
});

test('여러 손가락으로 한 번에 친 터치는 한 번만 센다', () => {
  const isNewTap = createTapFilter();
  assert.deepEqual([1000, 1000, 1008, 1015, 1030].map(isNewTap), [true, false, false, false, false]);
  assert.ok(isNewTap(1200));
});
