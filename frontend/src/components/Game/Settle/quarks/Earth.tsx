import TargetSpell, { type SpellProps } from "./TargetSpell";

/** 대지의 분노: 땅이 터지며 바위가 휘몰아친다 */
const Earth = (props: SpellProps) => (
  <TargetSpell
    {...props}
    parts={[
      // 바위가 떨어지며 흙과 돌이 튄다
      { file: "boulder.json", position: [4.1, -0.6, 0.2], scale: 1 },
      { file: "rock2.json", position: [4.6, 0, 0.5], scale: 0.6 },
      // 작은 폭발이 먼저 앞에서, 큰 폭발이 뒤이어 상대 자리에서 일어난다
      { file: "earth.json", position: [1.6, -0.8, 0.3], scale: 0.35 },
    ]}
    camera={0}
    duration={5500}
    sounds={["/bgm/dark.mp3"]}
  />
);

export default Earth;
