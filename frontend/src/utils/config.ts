// 배포 환경별 설정 (REACT_APP_* 값은 빌드 시점에 고정됨)

// 기본값은 현재 페이지와 같은 origin 의 /api/
export const API_BASE_URL = '/api/';

export const WEBSOCKET_URL =
  `${window.location.protocol === 'https:' ? 'wss' : 'ws'}://${window.location.host}/api/socket`;

// 음성 감정 분석 서버 주소. 비어 있으면 콤보 보너스 없이 진행
export const VOICE_API_URL = (import.meta.env.REACT_APP_VOICE_API_URL || '').replace(/\/+$/, '');

// OpenVidu 음성 채팅 사용 여부
export const OPENVIDU_ENABLED = import.meta.env.REACT_APP_OPENVIDU_ENABLED === 'true';
