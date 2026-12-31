// 방어 미니게임 규칙

/** 바람을 이만큼 불면 성공 */
export const BLOW_DURATION = 5000;
const BLOW_LEVEL = 50;
const MAX_FRAME = 100;

/** 이번 프레임에 바람을 분 시간(ms). 화면이 멈췄던 시간은 불었다고 보지 않는다 */
export const blownTime = (level: number, elapsed: number) =>
  level > BLOW_LEVEL ? Math.min(elapsed, MAX_FRAME) : 0;

const TAP_INTERVAL = 60;

/**
 * 연타로 셀 터치인지 확인하는 함수를 만든다.
 * 두 손으로 번갈아 두드리는 것은 모두 세고, 여러 손가락으로 한 번에 친 것은 스페이스바처럼 한 번으로 센다
 */
export const createTapFilter = () => {
  let last = -Infinity;
  return (time: number) => {
    if (time - last < TAP_INTERVAL) return false;
    last = time;
    return true;
  };
};
