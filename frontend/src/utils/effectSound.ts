// 마법 효과음. iPhone 과 iPad 는 화면을 만진 순간에 한 번 재생해 둔 오디오만 나중에 소리를 낼 수 있어서,
// 첫 터치 때 몇 개를 재생해 두고 돌려 쓴다
const POOL_SIZE = 8;
const SILENCE = 'data:audio/wav;base64,UklGRjQAAABXQVZFZm10IBAAAAABAAEAQB8AAEAfAAABAAgAZGF0YRAAAACAgICAgICAgICAgICAgICA';

const pool: HTMLAudioElement[] = [];
let next = 0;

const unlock = () => {
  document.removeEventListener('touchend', unlock);
  document.removeEventListener('click', unlock);
  while (pool.length < POOL_SIZE) {
    const audio = new Audio(SILENCE);
    audio.play().catch(() => {});
    pool.push(audio);
  }
};

/** 다음 터치 때 효과음을 낼 수 있게 준비한다 */
export const unlockEffects = () => {
  if (pool.length > 0) return;
  document.addEventListener('touchend', unlock);
  document.addEventListener('click', unlock);
};

export const playEffect = (src: string) => {
  const audio = pool.length > 0 ? pool[next++ % pool.length] : new Audio();
  audio.src = src;
  audio.play().catch((error) => console.log('효과음 재생 중단', error));
  return audio;
};
