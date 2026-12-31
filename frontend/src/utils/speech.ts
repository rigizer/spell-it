import { isIos, isMobileDevice, type Device } from './device.ts';

const IN_APP: [RegExp, string][] = [
  [/KAKAOTALK/i, '카카오톡'],
  [/NAVER\(|; ?NAVER|NAVER\//i, '네이버 앱'],
  [/DaumApps/i, '다음 앱'],
  [/Instagram/i, '인스타그램'],
  [/FBAN|FBAV|FB_IAB/i, '페이스북'],
  [/ Line\//i, '라인'],
];

/** 다른 앱 안에서 열린 브라우저면 그 앱의 이름, 아니면 null */
export const findInAppBrowser = (browser: Device) => {
  const { userAgent, standalone } = browser;
  const known = IN_APP.find(([pattern]) => pattern.test(userAgent));
  if (known) return known[1];
  // 이름을 밝히지 않는 앱: 안드로이드는 wv 가 붙고, iOS 는 Safari 표시가 없다 (홈 화면에 추가한 앱도 없으므로 제외)
  const isWebView = /; wv\)/.test(userAgent)
    || (isIos(browser) && !standalone && !/Safari\//.test(userAgent));
  return isWebView ? '다른 앱' : null;
};

export type SpeechWarning = { title: string; message: string };

/** 매칭 전에 알려야 할 음성 인식 문제. 없으면 null */
export const getSpeechWarning = (browser: Device, hasRecognition: boolean): SpeechWarning | null => {
  const ios = isIos(browser);
  const recommended = ios ? 'Safari' : 'Chrome';
  const inApp = findInAppBrowser(browser);
  if (inApp) {
    return {
      title: `${recommended}에서 열어 주세요`,
      message: `${inApp} 안에서는 마이크나 음성 인식이 막힐 수 있어요. 주문이 인식되지 않으면 공격할 수 없어요.\n`
        + `메뉴에서 ‘다른 브라우저로 열기’를 누르거나 주소를 복사해 ${recommended}에서 열어 주세요.`,
    };
  }
  if (!hasRecognition) {
    return {
      title: '이 브라우저에서는 공격할 수 없어요',
      message: '주문을 소리 내어 외쳐야 공격할 수 있는데, 이 브라우저는 음성 인식을 지원하지 않아요.\n'
        + `${isMobileDevice(browser) ? recommended : 'Chrome이나 Edge'} 최신 버전에서 열어 주세요.`,
    };
  }
  if (ios && /CriOS|FxiOS|EdgiOS|OPiOS|OPT\/|DuckDuckGo|Whale/.test(browser.userAgent)) {
    return {
      title: 'Safari를 권장해요',
      message: 'iPhone과 iPad에서는 Safari가 아니면 음성 인식이 거부될 수 있어요.\n'
        + '주문을 외쳐도 글자 색이 변하지 않으면 Safari에서 열어 주세요.',
    };
  }
  return null;
};

const SIRI_HINT = 'iPhone·iPad 설정에서 Siri 또는 받아쓰기가 켜져 있는지 확인해 주세요.';

/** 대전 중에 음성 인식이 실패한 이유. 말이 없어 끝난 것처럼 알릴 필요가 없으면 null */
export const speechErrorMessage = (error: string, device: Device) => {
  const ios = isIos(device);
  switch (error) {
    case 'not-allowed':
      return `마이크를 쓸 수 없어요. 브라우저에서 마이크 사용을 허용해 주세요.${ios ? ` ${SIRI_HINT}` : ''}`;
    case 'service-not-allowed':
      return ios
        ? `음성 인식을 시작하지 못했어요. ${SIRI_HINT}`
        : '이 브라우저에서는 음성 인식이 막혀 있어요. Chrome에서 열어 주세요.';
    case 'audio-capture':
      return '마이크 소리를 받지 못했어요. 마이크 연결을 확인하고, 마이크를 쓰는 다른 앱을 닫아 주세요.';
    case 'network':
      return '음성 인식 서버에 연결하지 못했어요. 인터넷 연결을 확인해 주세요.';
    case 'language-not-supported':
      return '이 브라우저는 한국어 음성 인식을 지원하지 않아요. Chrome에서 열어 주세요.';
    case 'unsupported':
      return '이 브라우저는 음성 인식을 지원하지 않아 주문을 외칠 수 없어요.';
    case 'not-started':
      return `음성 인식이 아직 시작되지 않았어요. 마이크 사용을 허용해 주세요.${ios ? ` ${SIRI_HINT}` : ''}`;
    default:
      return null;
  }
};
