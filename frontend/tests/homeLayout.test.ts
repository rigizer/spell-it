import assert from 'node:assert/strict';
import test from 'node:test';

import { homeLayout, pixelsToWorld, touchPixelRatio } from '../src/utils/homeLayout.ts';

test('가로로 넓은 화면은 기존 배치와 같다', () => {
  for (const [width, height] of [[1920, 1080], [1366, 768], [2560, 1080]]) {
    assert.deepEqual(homeLayout(width, height), { cameraZ: 5, character: [0, 0, 0], menu: [0, 0, 0] });
  }
});

test('어떤 크기에서도 친구 버튼과 덱 버튼이 화면 안에 있다', () => {
  for (let width = 320; width <= 2560; width += 80) {
    for (let height = 320; height <= 1440; height += 80) {
      const { cameraZ, character, menu } = homeLayout(width, height);
      const halfHeight = pixelsToWorld(height / 2, height, cameraZ);
      const halfWidth = halfHeight * width / height;
      assert.ok(-6.3 + character[0] > -halfWidth, `${width}x${height} 친구`);
      assert.ok((width >= height ? 6.3 : 4.8) + menu[0] < halfWidth, `${width}x${height} 덱`);
      assert.ok(3.3 + menu[1] < halfHeight && -3.2 + menu[1] > -halfHeight, `${width}x${height} 마법진`);
    }
  }
});

test('세로 화면에서는 캐릭터와 마법진이 위아래로 나뉜다', () => {
  const { character, menu } = homeLayout(390, 844);
  assert.ok(character[1] - 3.3 > menu[1] + 3.3);
});

test('태블릿은 그리는 픽셀 수를 제한하고 휴대폰은 2배로 그린다', () => {
  assert.equal(touchPixelRatio(390, 844, 3), 2);
  assert.ok(touchPixelRatio(1024, 1366, 2) < 1.4);
  assert.equal(touchPixelRatio(800, 1280, 1), 1);
});
