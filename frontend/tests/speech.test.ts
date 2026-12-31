import assert from 'node:assert/strict';
import test from 'node:test';

import { findInAppBrowser, getSpeechWarning, speechErrorMessage } from '../src/utils/speech.ts';

const IOS = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko)';
const safari = { userAgent: `${IOS} Version/18.5 Mobile/15E148 Safari/604.1` };
const iosChrome = { userAgent: `${IOS} CriOS/140.0.0.0 Mobile/15E148 Safari/604.1` };
const ANDROID = 'Mozilla/5.0 (Linux; Android 16; SM-S938N) AppleWebKit/537.36 (KHTML, like Gecko)';
const chrome = { userAgent: `${ANDROID} Chrome/140.0.0.0 Mobile Safari/537.36` };
const samsung = { userAgent: `${ANDROID} SamsungBrowser/29.0 Chrome/136.0.0.0 Mobile Safari/537.36` };
const pc = { userAgent: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36' };
const ipad = {
  userAgent: 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Safari/605.1.15',
  platform: 'MacIntel',
  maxTouchPoints: 5,
};

test('앱 안의 브라우저를 구분한다', () => {
  const inApp = (userAgent: string) => findInAppBrowser({ userAgent });
  assert.equal(inApp(`${ANDROID} Version/4.0 Chrome/140.0.0.0 Mobile Safari/537.36 KAKAOTALK 11.2.0`), '카카오톡');
  assert.equal(inApp(`${IOS} Mobile/15E148 KAKAOTALK 11.2.0`), '카카오톡');
  assert.equal(inApp(`${IOS} Mobile/15E148 NAVER(inapp; search; 2000; 12.10.0; 16PRO)`), '네이버 앱');
  assert.equal(inApp(`${IOS} Mobile/22F76 Instagram 380.0.0.0`), '인스타그램');
  assert.equal(inApp('Mozilla/5.0 (Linux; Android 16; SM-S938N; wv) AppleWebKit/537.36 Version/4.0 Chrome/140.0.0.0 Mobile Safari/537.36'), '다른 앱');
  assert.equal(inApp(`${IOS} Mobile/15E148`), '다른 앱');
});

test('일반 브라우저와 홈 화면에 추가한 앱은 앱 안의 브라우저가 아니다', () => {
  for (const browser of [safari, iosChrome, chrome, samsung, pc, ipad]) assert.equal(findInAppBrowser(browser), null);
  assert.equal(findInAppBrowser({ userAgent: `${IOS} Mobile/15E148`, standalone: true }), null);
});

test('음성 인식을 쓸 수 있는 브라우저에는 안내하지 않는다', () => {
  for (const browser of [safari, chrome, samsung, pc, ipad]) assert.equal(getSpeechWarning(browser, true), null);
});

test('상황에 맞는 브라우저를 권한다', () => {
  const kakao = `${IOS} Mobile/15E148 KAKAOTALK 11.2.0`;
  assert.match(getSpeechWarning({ userAgent: kakao }, true)!.title, /Safari/);
  assert.match(getSpeechWarning({ userAgent: `${ANDROID} Chrome/140.0 KAKAOTALK 11.2.0` }, false)!.title, /Chrome/);
  assert.match(getSpeechWarning(iosChrome, true)!.message, /Safari/);
  const firefox = { userAgent: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0' };
  assert.match(getSpeechWarning(firefox, false)!.message, /Edge/);
  assert.match(getSpeechWarning({ userAgent: 'Mozilla/5.0 (Android 16; Mobile; rv:140.0) Gecko/140.0 Firefox/140.0' }, false)!.message, /Chrome/);
});

test('음성 인식 오류의 이유를 알린다', () => {
  for (const error of ['not-allowed', 'service-not-allowed', 'audio-capture', 'network', 'unsupported', 'not-started']) {
    assert.ok(speechErrorMessage(error, chrome));
    assert.doesNotMatch(speechErrorMessage(error, chrome)!, /Siri/);
  }
  assert.match(speechErrorMessage('service-not-allowed', safari)!, /Siri/);
  assert.match(speechErrorMessage('service-not-allowed', ipad)!, /Siri/);
  assert.equal(speechErrorMessage('no-speech', chrome), null);
  assert.equal(speechErrorMessage('aborted', safari), null);
});
