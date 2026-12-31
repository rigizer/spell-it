export type Device = {
  userAgent: string;
  platform?: string;
  maxTouchPoints?: number;
  standalone?: boolean; // iOS 홈 화면에 추가한 앱으로 열었는지
};

const isTouchMac = ({ userAgent, platform = '', maxTouchPoints = 0 }: Device) =>
  maxTouchPoints > 1 && (platform === 'MacIntel' || /Macintosh/.test(userAgent));

/** 아이패드는 데스크톱 Safari 와 같은 이름을 써서 터치 지원으로 구분한다 */
export const isIos = (device: Device) => /iPhone|iPad|iPod/.test(device.userAgent) || isTouchMac(device);

/**
 * 휴대폰이나 태블릿인지. 안드로이드 태블릿의 Chrome 은 기본이 '데스크톱 사이트'라서 리눅스 PC 와 같은 이름을 쓴다.
 * 기본 입력이 손가락(isCoarse)이면 태블릿으로 본다
 */
export const isMobileDevice = (device: Device, isCoarse = false) =>
  /Android|iPhone|iPad|iPod|Mobile/i.test(device.userAgent)
  || isTouchMac(device)
  || (isCoarse && (device.maxTouchPoints ?? 0) > 1 && /X11; Linux/.test(device.userAgent));

export const getDevice = (): Device => {
  const { userAgent, platform, maxTouchPoints } = navigator;
  return { userAgent, platform, maxTouchPoints, standalone: 'standalone' in navigator && !!navigator.standalone };
};

/** 지금 쓰는 기기가 휴대폰이나 태블릿인지 */
export const isMobile = () => isMobileDevice(getDevice(), window.matchMedia('(pointer: coarse)').matches);
