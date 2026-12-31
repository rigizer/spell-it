import assert from 'node:assert/strict';
import test from 'node:test';
import { setImmediate as tick } from 'node:timers/promises';

import { createLatestSaver } from '../src/utils/latestSaver.ts';

const setup = () => {
  const requests: { value: number; resolve: () => void; reject: (error: Error) => void }[] = [];
  const errors: unknown[] = [];
  const saver = createLatestSaver<number>(
    (value) => new Promise<void>((resolve, reject) => requests.push({ value, resolve, reject })),
    (error) => errors.push(error),
  );
  return { requests, errors, saver };
};

test('한 번에 하나씩 보내고, 기다리는 동안 바뀐 값은 마지막 것만 보낸다', async () => {
  const { requests, saver } = setup();
  for (const value of [1, 2, 3]) saver.push(value);
  await tick();
  assert.deepEqual(requests.map((r) => r.value), [1]);
  requests[0].resolve();
  await tick();
  assert.deepEqual(requests.map((r) => r.value), [1, 3]);
  assert.equal(saver.isIdle(), false);
  requests[1].resolve();
  await tick();
  assert.equal(saver.isIdle(), true);
  saver.push(4);
  assert.equal(requests.length, 3);
});

test('실패해도 새 값이 있으면 이어서 저장하고, 마지막 값이 실패했을 때만 알린다', async () => {
  const { requests, errors, saver } = setup();
  saver.push(1);
  saver.push(2);
  requests[0].reject(new Error('첫 번째'));
  await tick();
  assert.deepEqual(errors, []);
  assert.equal(requests[1].value, 2);
  requests[1].reject(new Error('두 번째'));
  await tick();
  assert.equal(errors.length, 1);
  assert.equal(saver.isIdle(), true);
});

test('취소하면 아직 보내지 않은 값을 버린다', async () => {
  const { requests, saver } = setup();
  saver.push(1);
  saver.push(2);
  saver.cancel();
  requests[0].resolve();
  await tick();
  assert.equal(requests.length, 1);
});
