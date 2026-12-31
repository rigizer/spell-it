// 화면을 벗어날 때 한 번에 취소할 수 있는 타이머 묶음
export const createTimers = () => {
  const ids = new Set<ReturnType<typeof setTimeout>>();
  let cleared = false;
  const add = (id: ReturnType<typeof setTimeout>) => {
    if (cleared) clearTimeout(id);
    else ids.add(id);
    return id;
  };
  return {
    after: (callback: () => void, ms: number) => add(setTimeout(callback, ms)),
    every: (callback: () => void, ms: number) => add(setInterval(callback, ms)),
    clear() {
      cleared = true;
      ids.forEach((id) => clearTimeout(id)); // setInterval 도 같은 방식으로 취소된다
      ids.clear();
    },
  };
};
