import { useEffect } from 'react';

type Viewport = { height: number; offsetTop: number; scale: number };

/** 화상 키보드에 가려지지 않은 영역. 키보드가 없거나 손가락으로 확대한 상태면 null */
export const keyboardVisibleArea = (viewport: Viewport, windowHeight: number) => {
  if (viewport.scale > 1.05 || windowHeight - viewport.height < 100) return null;
  return { top: Math.round(viewport.offsetTop), height: Math.round(viewport.height) };
};

/** 키보드가 떠 있는 동안 보이는 영역을 --visible-top, --visible-height 로 알려준다 (Lobby.css) */
export const useVisibleArea = () => {
  useEffect(() => {
    const viewport = window.visualViewport;
    if (!viewport) return;
    const { style } = document.documentElement;
    let lastHeight = 0;

    const clear = () => {
      style.removeProperty('--visible-top');
      style.removeProperty('--visible-height');
      lastHeight = 0;
    };
    const update = () => {
      const input = document.activeElement;
      const area = input instanceof HTMLInputElement ? keyboardVisibleArea(viewport, window.innerHeight) : null;
      if (!area) {
        clear();
        return;
      }
      style.setProperty('--visible-top', `${area.top}px`);
      style.setProperty('--visible-height', `${area.height}px`);
      if (area.height === lastHeight) return;
      lastHeight = area.height;
      input?.scrollIntoView({ block: 'center' });
    };

    viewport.addEventListener('resize', update);
    viewport.addEventListener('scroll', update);
    return () => {
      viewport.removeEventListener('resize', update);
      viewport.removeEventListener('scroll', update);
      clear();
    };
  }, []);
};
