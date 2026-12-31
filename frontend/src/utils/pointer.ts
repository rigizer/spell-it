import { useSyncExternalStore, type KeyboardEvent } from 'react';

const noHover = window.matchMedia('(hover: none)');

/** 마우스를 올릴 수 없는 기기인지 */
export const useNoHover = () => useSyncExternalStore(
  (onChange) => {
    noHover.addEventListener('change', onChange);
    return () => noHover.removeEventListener('change', onChange);
  },
  () => noHover.matches,
);

let lastPointer = '';
window.addEventListener('pointerdown', (e) => { lastPointer = e.pointerType; }, { capture: true, passive: true });
window.addEventListener('keydown', () => { lastPointer = ''; }, { capture: true, passive: true });

/** 방금 누른 것이 손가락인지. 터치 화면이 있는 노트북도 있으므로 기기가 아니라 누를 때마다 구분한다 */
export const isTouched = () => lastPointer === 'touch' || (lastPointer === 'pen' && noHover.matches);

/** button 태그로 바꾸기 어려운 요소를 키보드로도 누를 수 있게 한다 */
export const pressable = (onPress: () => void) => ({
  role: 'button',
  tabIndex: 0,
  onClick: onPress,
  onKeyDown: (e: KeyboardEvent) => {
    if (e.key !== 'Enter' && e.key !== ' ') return;
    e.preventDefault();
    onPress();
  },
});
