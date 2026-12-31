type ApiError = { response?: { data?: { message?: unknown } } };

/** 서버가 알려준 이유. 없으면(연결 실패, 프록시의 오류 화면 등) fallback */
export const apiErrorMessage = (error: unknown, fallback: string) => {
  const message = (error as ApiError | undefined)?.response?.data?.message;
  return typeof message === 'string' && message ? message : fallback;
};
