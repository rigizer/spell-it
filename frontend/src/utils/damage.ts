// 분노의 외침(콤보)에 성공하면 분노 확률(0~1)에 비례해 최대 30% 까지 데미지가 늘어난다
export const COMBO_BONUS = 0.3;
const DEFENSE_RATE = 0.8;

const ratio = (value: unknown) =>
  typeof value === 'number' && value > 0 ? Math.min(value, 1) : 0;

// 감정 분석 결과를 콤보 값으로 바꾼다. 분노가 아니거나 결과가 이상하면 보너스가 없다
export const comboFromEmotion = (result: { emotion?: string; value?: unknown } | null | undefined) =>
  result?.emotion === 'angry' ? ratio(result.value) : 0;

export const comboMultiplier = (combo: unknown) => 1 + COMBO_BONUS * ratio(combo);

export const comboBonusPercent = (combo: unknown) => Math.round((comboMultiplier(combo) - 1) * 100);

type Attack = {
  power: number;    // 카드의 위력
  accuracy: number; // 영창 정확도 (0~1)
  combo: unknown;   // 공격한 플레이어의 콤보 값
  defended: boolean;
  hp: number;       // 맞는 플레이어의 체력
};

// 두 클라이언트가 각자 계산하므로 같은 값에서 항상 같은 결과가 나와야 한다
export const attackDamage = ({ power, accuracy, combo, defended, hp }: Attack) => {
  let damage = power * ratio(accuracy) * comboMultiplier(combo);
  if (defended) damage *= DEFENSE_RATE;
  return Math.min(damage, hp);
};
