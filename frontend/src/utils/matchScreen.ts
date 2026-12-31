// 휴대폰과 태블릿에서 대전 중에 화면이 움직이거나 꺼지는 것을 막는다. 돌려준 함수를 부르면 원래대로 돌아간다

/** 확대, 스크롤, 당겨서 새로고침, 길게 누르기 메뉴를 막는다 */
export const lockGestures = () => {
  const root = document.documentElement;
  const viewport = document.querySelector<HTMLMetaElement>('meta[name="viewport"]');
  const original = viewport?.content;
  // 로비에서 확대한 채로 들어왔으면 되돌린다
  if (viewport) viewport.content = `${original}, maximum-scale=1`;

  // 되돌리지 못했으면 직접 줄일 수 있게 둔다
  const isZoomed = () => (window.visualViewport?.scale ?? 1) > 1.01;
  const update = () => root.classList.toggle('gesture-lock', !isZoomed());
  const preventMove = (e: TouchEvent) => {
    if (e.cancelable && !isZoomed()) e.preventDefault();
  };
  const preventMenu = (e: Event) => e.preventDefault();

  update();
  window.visualViewport?.addEventListener('resize', update);
  document.addEventListener('touchmove', preventMove, { passive: false });
  document.addEventListener('contextmenu', preventMenu);
  return () => {
    window.visualViewport?.removeEventListener('resize', update);
    document.removeEventListener('touchmove', preventMove);
    document.removeEventListener('contextmenu', preventMenu);
    root.classList.remove('gesture-lock');
    if (viewport && original !== undefined) viewport.content = original;
  };
};

/** 화면이 꺼지면 연결이 끊겨 패배하므로 켜진 상태로 둔다 */
export const keepScreenOn = () => {
  if (!('wakeLock' in navigator)) return () => {};
  let lock: WakeLockSentinel | null = null;
  let isOver = false;
  // 다른 앱에 다녀오면 풀리므로 돌아올 때마다 다시 요청한다
  const request = async () => {
    if (document.visibilityState !== 'visible') return;
    try {
      const newLock = await navigator.wakeLock.request('screen');
      if (isOver) await newLock.release();
      else lock = newLock;
    } catch (error) {
      console.log('화면 꺼짐 방지를 사용할 수 없음', error);
    }
  };
  request();
  document.addEventListener('visibilitychange', request);
  return () => {
    isOver = true;
    document.removeEventListener('visibilitychange', request);
    lock?.release().catch(() => {});
  };
};
