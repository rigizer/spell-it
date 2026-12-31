// 카드 코드, 캐릭터 이름 등으로 파일명이 정해지는 이미지. 빌드 시 전부 번들에 포함된다.
const images = import.meta.glob<string>(
  '../assets/{InGame,card,character,effect,result}/**/*.png',
  { eager: true, query: '?url', import: 'default' }
);

/** src/assets 기준 경로로 이미지 URL 을 얻는다. 예: assetImage('card/front/fire1.png') */
export const assetImage = (path: string) => images[`../assets/${path}`];
