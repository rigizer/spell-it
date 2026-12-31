import axios, { type InternalAxiosRequestConfig } from 'axios'
import { API_BASE_URL } from '@/utils/config'
import { getValidToken, SessionExpiredError } from '@/utils/auth'

const API = axios.create({
    baseURL: API_BASE_URL,
    headers: {
      "Content-Type": "application/json",
    },
    // withCredentials: true,
})

let handleSessionExpired = () => {};
/** 재발급도 할 수 없어 다시 로그인해야 할 때 실행된다 */
export const onSessionExpired = (handler: () => void) => { handleSessionExpired = handler };

const authorize = async (config: InternalAxiosRequestConfig, rejected?: string) => {
  try {
    config.headers.Authorization = `Bearer ${await getValidToken(rejected)}`;
  } catch (error) {
    if (error instanceof SessionExpiredError) handleSessionExpired();
    throw error;
  }
  return config;
};

// 로그인이 필요한 요청(Authorization 헤더가 있는 요청)은 항상 최신 토큰으로 보낸다
API.interceptors.request.use((config) =>
  config.headers.Authorization ? authorize(config) : config);

type RetryConfig = InternalAxiosRequestConfig & { retried?: boolean };

API.interceptors.response.use(undefined, async (error) => {
  const config: RetryConfig | undefined = error.config;
  const token = String(config?.headers.Authorization ?? '').replace('Bearer ', '');
  if (error.response?.status !== 401 || !config || !token || config.retried) throw error;
  config.retried = true;
  return API(await authorize(config, token));
});

export default API;
