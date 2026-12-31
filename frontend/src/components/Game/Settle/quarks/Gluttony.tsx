import TargetSpell, { type SpellProps } from "./TargetSpell";

/** 탐닉의 심연: 심연의 거인이 빛을 끌어당겨 집어삼킨다 */
const Gluttony = (props: SpellProps) => (
  <TargetSpell
    {...props}
    parts={[{ file: "gluttony.json", position: [4.3, -0.5, 0.3], scale: 1 }]}
    camera={0}
    duration={5500}
    sounds={["/bgm/dark.mp3"]}
  />
);

export default Gluttony;
