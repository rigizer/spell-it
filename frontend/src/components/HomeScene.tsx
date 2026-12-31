import { useLayoutEffect, useState } from "react";
import { type ThreeEvent, useThree } from "@react-three/fiber";

import BigMagicCircle from "@/assets/models/BigMagicCircle";
import Undercha from "@/assets/models/Undercha";
import QuickstartButton from "@/assets/models/QuickstartButton";
import DeckButton from "@/assets/models/DeckButton";
import MypageButton from "@/assets/models/MypageButton";
import CharacterButton from "@/assets/models/CharacterButton";
import AKDefault from "@/assets/models/AKDefault";
import CBDefault from "@/assets/models/CB_default";
import LUNADefault from "@/assets/models/LUNA_default";
import FriendBtn from "@/assets/models/FriendBtn";
import LogoutBtn from "@/assets/models/LogoutBtn";
import { Sound } from "@/store/music";
import { homeLayout, pixelsToWorld } from "@/utils/homeLayout";

type Props = {
  characterName?: string,
  onFriend: () => void,
  onLogout: () => void,
  onQuickStart: () => void,
};

const HomeScene = ({ characterName, onFriend, onLogout, onQuickStart }: Props) => {
  const { buttonClick } = Sound();
  const { width, height } = useThree((state) => state.size);
  const camera = useThree((state) => state.camera);
  const { cameraZ, character, menu } = homeLayout(width, height);

  useLayoutEffect(() => {
    camera.position.set(0, 0, cameraZ);
    camera.lookAt(0, 0, 0);
  }, [camera, cameraZ]);

  // 화면이 작으면 버튼이 손가락보다 작아지므로 보이지 않는 누르는 영역을 48px 까지 넓힌다
  const [isTouchDevice] = useState(() => window.matchMedia("(pointer: coarse)").matches);
  const touchSize = isTouchDevice ? pixelsToWorld(48, height, cameraZ) : 0;
  const touchArea = (onClick: () => void) => touchSize > 1 && (
    <mesh visible={false} onClick={(e: ThreeEvent<MouseEvent>) => { e.stopPropagation(); onClick(); }}>
      <planeGeometry args={[touchSize, touchSize]} />
    </mesh>
  );

  return (
    <>
      <ambientLight intensity={0.8 * Math.PI} />

      <group position={character}>
        {characterName === "AK" && <AKDefault position={[-3, 0.2, 0]} />}
        {characterName === "CB" && <CBDefault position={[-3, 0.2, 0]} />}
        {characterName === "LUNA" && <LUNADefault position={[-3, 0.2, 0]} />}
        <Undercha position={[-2.7, -2.5, 0]} />
        <FriendBtn position={[-5.8, 1, 0]} onClick={onFriend} />
        <LogoutBtn position={[-5.8, -0.5, 0]} onClick={onLogout} />
        <group position={[-5.8, 1, 0]}>{touchArea(onFriend)}</group>
        <group position={[-5.8, -0.5, 0]}>{touchArea(onLogout)}</group>
      </group>

      <group position={menu}>
        <BigMagicCircle
          position={[2, 0, 0]}
          rotation={[0, Math.PI / 3, Math.PI / 2]}
        />
        <QuickstartButton
          position={[2, 0, 0]}
          rotation={[Math.PI / 2, 0, Math.PI / 6]}
          menuPosition={menu}
          onClick={() => {
            buttonClick();
            onQuickStart();
          }}
        />
        <DeckButton
          position={[3.7, -1.5, 1.3]}
          rotation={[Math.PI / 2, 0, Math.PI / 6]}
          onClick={() => buttonClick()}
        />
        <MypageButton
          position={[-0.1, -1.5, -1]}
          rotation={[Math.PI / 2, 0, Math.PI / 6]}
          onClick={() => buttonClick()}
        />
        <CharacterButton
          position={[1.8, 2.5, 0.1]}
          rotation={[Math.PI / 2, 0, Math.PI / 6]}
          onClick={() => buttonClick()}
        />
      </group>
    </>
  );
};

export default HomeScene;
