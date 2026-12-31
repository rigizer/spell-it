type Device = { userAgent: string; platform?: string; maxTouchPoints?: number };

/** 휴대폰이나 태블릿인지. 아이패드는 데스크톱 Safari 와 같은 이름을 써서 터치 지원으로 구분한다 */
export const isMobileDevice = ({ userAgent, platform = '', maxTouchPoints = 0 }: Device) =>
  /Android|iPhone|iPad|iPod|Mobile/i.test(userAgent) || (platform === 'MacIntel' && maxTouchPoints > 1);
