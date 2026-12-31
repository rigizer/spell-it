import TargetSpell, { type SpellProps } from "./TargetSpell";

/** 얼음의 송곳: 얼음 송곳이 땅에서 차례로 솟아 상대를 꿰뚫는다 */
const IceSpike = (props: SpellProps) => (
  <TargetSpell
    {...props}
    parts={[{ file: "icespike.json", position: [4.1, -0.8, 0.3], scale: 1 }]}
    camera={0}
    duration={5500}
    sounds={["/bgm/icecrack.mp3", "/bgm/icespell.mp3"]}
  />
);

export default IceSpike;
