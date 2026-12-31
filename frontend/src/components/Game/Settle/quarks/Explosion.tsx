import TargetSpell, { type SpellProps } from "./TargetSpell";

/** 진홍의 발화: 상대가 있는 곳에서 불꽃이 연달아 터진다 */
const Explosion = (props: SpellProps) => (
  <TargetSpell
    {...props}
    parts={[{ file: "bomb.json", position: [4.6, -0.5, 0.3], scale: 0.17, repeat: 0.7 }]}
    camera={0}
    duration={4500}
    sounds={["/bgm/fireball.mp3"]}
    soundInterval={700}
  />
);

export default Explosion;
