/**
 * 전체 값을 저장하는 요청을 한 번에 하나씩만 보낸다. 저장하는 동안 여러 번 바뀌면 마지막 값만 이어서 저장하므로,
 * 응답 순서와 관계없이 서버에는 항상 마지막 값이 남는다.
 *
 * @param onError 마지막 값을 저장하지 못했을 때. 그 사이에 새 값이 있으면 새 값을 저장하고 알리지 않는다
 */
export const createLatestSaver = <T>(save: (value: T) => Promise<unknown>, onError: (error: unknown) => void) => {
  let pending: { value: T } | null = null;
  let saving = false;

  const run = async () => {
    saving = true;
    while (pending) {
      const { value } = pending;
      pending = null;
      try {
        await save(value);
      } catch (error) {
        if (!pending) onError(error);
      }
    }
    saving = false;
  };

  return {
    push(value: T) {
      pending = { value };
      if (!saving) run();
    },
    isIdle: () => !saving && !pending,
    /** 아직 보내지 않은 값을 버린다 */
    cancel() {
      pending = null;
    },
  };
};
