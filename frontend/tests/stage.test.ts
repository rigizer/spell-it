import assert from 'node:assert/strict';
import test from 'node:test';

import { fitFov, fitStage } from '../src/utils/stage.ts';

test('PC 전체 화면에서는 줄이지 않는다', () => {
  assert.deepEqual(fitStage(1920, 1080), { scale: 1, width: 1920, height: 1080 });
  assert.equal(fitStage(1920, 950).scale, 1);
});

test('작은 화면은 줄여서 필요한 크기를 확보하고 빈틈없이 채운다', () => {
  for (const [w, h] of [[640, 360], [667, 375], [740, 360], [844, 390], [1024, 768], [1180, 820], [1366, 768], [390, 844]]) {
    const { scale, width, height } = fitStage(w, h);
    assert.ok(scale < 1);
    assert.ok(width >= 1599.99 && height >= 889.99, `${w}x${h}`);
    assert.ok(Math.abs(width * scale - w) < 0.01 && Math.abs(height * scale - h) < 0.01);
  }
});

test('크기를 알 수 없으면 줄이지 않는다', () => {
  assert.equal(fitStage(0, 0).scale, 1);
});

test('좁은 화면에서도 16:9 화면과 같은 너비를 본다', () => {
  const halfWidth = (fov: number, aspect: number) => Math.tan((fov * Math.PI) / 360) * aspect;
  assert.equal(fitFov(75, 1920 / 1080), 75);
  assert.equal(fitFov(75, 2560 / 1080), 75);
  for (const aspect of [1920 / 1200, 1024 / 768, 960 / 1040]) {
    assert.ok(Math.abs(halfWidth(fitFov(75, aspect), aspect) - halfWidth(75, 16 / 9)) < 1e-9);
  }
});
