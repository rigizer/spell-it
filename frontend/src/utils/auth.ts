import { API_BASE_URL } from '@/utils/config';
import { tokenExpiresAt } from '@/utils/token';

const ACCESS_TOKEN = 'token';
const REFRESH_TOKEN = 'refreshToken';
const EXPIRY_MARGIN = 60 * 1000;

/** 다시 로그인해야 하는 상태. 서버에 잠시 연결할 수 없는 경우와 구분한다 */
export class SessionExpiredError extends Error {}

export const getAccessToken = () => sessionStorage.getItem(ACCESS_TOKEN);

export const saveTokens = (tokens: { accessToken: string; refreshToken: string }) => {
  sessionStorage.setItem(ACCESS_TOKEN, tokens.accessToken);
  sessionStorage.setItem(REFRESH_TOKEN, tokens.refreshToken);
};

export const clearTokens = () => {
  sessionStorage.removeItem(ACCESS_TOKEN);
  sessionStorage.removeItem(REFRESH_TOKEN);
};

/** 서버에서도 토큰을 무효로 만든다. 요청이 실패해도 이 브라우저에서는 로그아웃된다 */
export const revokeTokens = () => {
  const token = getAccessToken();
  clearTokens();
  if (!token) return;
  fetch(`${API_BASE_URL}auth/logout`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    keepalive: true,
  }).catch((error) => console.log('로그아웃 요청 실패', error));
};

const reissue = async (accessToken: string) => {
  const refreshToken = sessionStorage.getItem(REFRESH_TOKEN);
  if (!refreshToken) throw new SessionExpiredError();
  const res = await fetch(`${API_BASE_URL}auth/reissue`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ accessToken, refreshToken }),
  });
  if ([429, 502, 503, 504].includes(res.status)) throw new Error(`reissue ${res.status}`);
  if (!res.ok) throw new SessionExpiredError();
  const tokens = await res.json();
  // 기다리는 동안 로그아웃하거나 다시 로그인했으면 덮어쓰지 않는다
  if (getAccessToken() !== accessToken) throw new Error('로그인 상태가 바뀌었습니다');
  saveTokens(tokens);
  return tokens.accessToken as string;
};

let reissuing: Promise<string> | null = null;

/**
 * 쓸 수 있는 Access Token 을 돌려준다. 곧 만료되거나 서버가 거부한 토큰(rejected)이면 재발급받는다.
 * 재발급하면 이전 Refresh Token 을 못 쓰게 되므로 동시에 하나만 요청한다.
 */
export const getValidToken = async (rejected?: string | null): Promise<string> => {
  if (reissuing) return reissuing;
  const token = getAccessToken();
  if (!token) throw new SessionExpiredError();
  if (token !== rejected && tokenExpiresAt(token) - Date.now() > EXPIRY_MARGIN) return token;
  reissuing = reissue(token).finally(() => { reissuing = null; });
  return reissuing;
};
