/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly REACT_APP_VOICE_API_URL?: string;
  readonly REACT_APP_OPENVIDU_ENABLED?: string;
  readonly REACT_APP_KAKAO_API_KEY?: string;
  readonly REACT_APP_HERE?: string;
}

interface Window {
  Kakao: any;
}
