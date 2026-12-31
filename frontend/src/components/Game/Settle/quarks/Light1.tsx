import TargetSpell, { type SpellProps } from "./TargetSpell";

/** 광휘의 섬광: 모인 빛이 상대가 있는 곳에서 번쩍인다 */
const Light1 = (props: SpellProps) => (
  <TargetSpell
    {...props}
    // 파일 안에서 빛이 오른쪽으로 13만큼 떨어져 있다
    parts={[{ file: "light.json", position: [2.4, -0.2, 0.3], scale: 0.2 }]}
    camera={1}
    duration={4500}
    sounds={["/bgm/light.mp3"]}
    soundInterval={1200}
  />
);

export default Light1;
