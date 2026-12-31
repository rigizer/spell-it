import assert from 'node:assert/strict';
import test from 'node:test';

import { attackDamage, comboBonusPercent, comboFromEmotion, comboMultiplier } from '../src/utils/damage.ts';

const attack = { power: 100, accuracy: 0.5, combo: 0, defended: false, hp: 500 };

const close = (actual: number, expected: number) =>
  assert.ok(Math.abs(actual - expected) < 1e-9, `${actual} != ${expected}`);

test('콤보가 없으면 위력 × 정확도', () => {
  assert.equal(attackDamage(attack), 50);
  assert.equal(attackDamage({ ...attack, defended: true }), 40);
});

test('콤보 값에 비례해 최대 30% 까지 늘어난다', () => {
  close(attackDamage({ ...attack, combo: 1 }), 65);
  close(attackDamage({ ...attack, combo: 0.5 }), 57.5);
  close(attackDamage({ ...attack, combo: 1, defended: true }), 52);
});

test('데미지는 남은 체력을 넘지 않는다', () => {
  assert.equal(attackDamage({ ...attack, power: 10000, combo: 1, hp: 30 }), 30);
});

test('콤보 값이 없거나 이상하면 보너스가 없고, 1 을 넘지 않는다', () => {
  for (const combo of [undefined, null, NaN, -1, '1', {}]) assert.equal(comboMultiplier(combo), 1);
  assert.equal(comboMultiplier(5), 1.3);
  assert.equal(comboBonusPercent(0.8), 24);
  assert.equal(comboBonusPercent(undefined), 0);
});

test('정확도를 계산할 수 없으면 데미지가 없다', () => {
  assert.equal(attackDamage({ ...attack, accuracy: NaN }), 0);
});

test('분노일 때만 콤보로 인정한다', () => {
  assert.equal(comboFromEmotion({ emotion: 'angry', value: 0.9 }), 0.9);
  assert.equal(comboFromEmotion({ emotion: 'happy', value: 0.9 }), 0);
  assert.equal(comboFromEmotion({ emotion: 'angry' }), 0);
  assert.equal(comboFromEmotion(null), 0);
});
