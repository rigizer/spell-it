import assert from 'node:assert/strict';
import test from 'node:test';

import { isMobileDevice } from '../src/utils/device.ts';

const mac = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15';

test('휴대폰과 태블릿을 구분한다', () => {
  assert.ok(isMobileDevice({ userAgent: 'Mozilla/5.0 (Linux; Android 16; Pixel 10) Chrome/140.0 Mobile Safari/537.36' }));
  assert.ok(isMobileDevice({ userAgent: 'Mozilla/5.0 (Linux; Android 16; SM-X910) Chrome/140.0 Safari/537.36' }));
  assert.ok(isMobileDevice({ userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X)' }));
  assert.ok(isMobileDevice({ userAgent: mac, platform: 'MacIntel', maxTouchPoints: 5 }));
});

test('맥과 터치 화면이 있는 윈도우 PC 는 데스크톱이다', () => {
  assert.ok(!isMobileDevice({ userAgent: mac, platform: 'MacIntel', maxTouchPoints: 0 }));
  assert.ok(!isMobileDevice({ userAgent: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/140.0', platform: 'Win32', maxTouchPoints: 10 }));
});

test('데스크톱 사이트로 열린 태블릿과 휴대폰도 구분한다', () => {
  const linux = 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36';
  assert.ok(isMobileDevice({ userAgent: linux, platform: 'Linux armv81', maxTouchPoints: 5 }, true));
  assert.ok(!isMobileDevice({ userAgent: linux, platform: 'Linux x86_64', maxTouchPoints: 10 }, false)); // 터치 노트북
  assert.ok(!isMobileDevice({ userAgent: linux, platform: 'Linux x86_64', maxTouchPoints: 0 }, false));
  assert.ok(isMobileDevice({ userAgent: mac, platform: 'iPhone', maxTouchPoints: 5 }));
});
