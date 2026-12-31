type Position = [x: number, y: number, z: number];

/** three 기본 카메라(시야각 75도)가 거리 1 에서 보는 높이의 절반 */
const HALF_HEIGHT = Math.tan((75 / 2) * (Math.PI / 180));

/**
 * 홈의 3D 배치. 가로로 넓으면 기존 배치 그대로 두고, 좁으면 전부 보일 때까지 카메라를 뒤로 뺀다.
 * 세로 화면은 캐릭터(친구, 로그아웃 포함)를 위에, 마법진(메뉴)을 아래에 놓는다.
 */
export const homeLayout = (width: number, height: number) => {
  const aspect = width / height;
  const center: Position = [0, 0, 0];
  if (aspect >= 1) {
    return { cameraZ: 5 * Math.max(1, 1.7 / aspect), character: center, menu: center };
  }
  // 두 묶음의 높이 합은 약 11.9, 폭은 약 5.2
  const halfHeight = Math.max(6.35, 2.8 / aspect);
  const gap = (halfHeight * 2 - 11.9) / 3;
  return {
    cameraZ: halfHeight / HALF_HEIGHT,
    character: [3.7, halfHeight - gap - 2.1, 0] as Position,
    menu: [-2.15, gap + 3.25 - halfHeight, 0] as Position,
  };
};

/** 3D 공간에서 화면의 픽셀 길이에 해당하는 길이 (z = 0 기준) */
export const pixelsToWorld = (pixels: number, height: number, cameraZ: number) =>
  pixels * (2 * cameraZ * HALF_HEIGHT) / height;

/** 태블릿은 화면이 크고 배율도 높아 그릴 픽셀이 지나치게 많아지므로 약 250만 개로 제한한다 */
export const touchPixelRatio = (width: number, height: number, deviceRatio: number) =>
  Math.min(deviceRatio, 2, Math.max(1, Math.sqrt(2_500_000 / (width * height))));
