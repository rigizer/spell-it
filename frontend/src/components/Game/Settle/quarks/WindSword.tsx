import TargetSpell, { type SpellProps } from "./TargetSpell";

/** 풍화의 검: 바람을 두른 칼이 차례로 내리꽂히며 벤다 */
const WindSword = (props: SpellProps) => (
  <TargetSpell
    {...props}
    parts={[{ file: "sword.json", position: [3.7, -0.8, 0.3], scale: 1 }]}
    camera={0}
    duration={4000}
    sounds={["/bgm/tornado.mp3"]}
  />
);

export default WindSword;
