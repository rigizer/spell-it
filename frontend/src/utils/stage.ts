// 대전 화면은 PC 배치를 그대로 쓰고, 이보다 작은 화면에서는 통째로 줄인다.
// 가로는 공격 화면(주문 상자와 양쪽 캐릭터), 세로는 카드 고르기 화면이 다 보이는 크기다
const MIN_WIDTH = 1600;
const MIN_HEIGHT = 890;

/** 화면 크기에 맞는 배율과, 그 배율로 줄였을 때 화면을 꽉 채우는 배치 크기 */
export const fitStage = (width: number, height: number) => {
  const scale = Math.min(1, width / MIN_WIDTH, height / MIN_HEIGHT) || 1;
  return { scale, width: width / scale, height: height / scale };
};

/** 화면 크기를 CSS 변수로 넘긴다. --vw, --vh 는 줄이기 전 기준의 1vw, 1vh 이고 --px 는 실제로 1px 로 보이는 길이다 */
export const applyStage = (element: HTMLElement) => {
  const { scale, width, height } = fitStage(element.clientWidth, element.clientHeight);
  const { style } = element;
  style.setProperty('--vw', `${width / 100}px`);
  style.setProperty('--vh', `${height / 100}px`);
  style.setProperty('--px', `${1 / scale}px`);
  style.setProperty('--stage-transform', scale === 1 ? 'none' : `scale(${scale})`);
};

const WIDE = 16 / 9;

/** 16:9 보다 좁은 화면에서도 좌우로 같은 범위가 보이는 세로 시야각(도) */
export const fitFov = (fov: number, aspect: number) => {
  if (aspect >= WIDE) return fov;
  const half = Math.atan((Math.tan((fov * Math.PI) / 360) * WIDE) / aspect);
  return (half * 360) / Math.PI;
};
