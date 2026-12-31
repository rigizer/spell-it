import { useState, useEffect, useRef } from "react";
import { Canvas, useFrame } from "@react-three/fiber";
// import { OrbitControls } from "@react-three/drei";
import * as THREE from "three";

// import { CBDefault1, AKDefault1, LUNADefault1 } from "./characters/Player1";
import { CBDefault1, AKDefault1, LUNADefault1 } from "./characters/Player1";
import { AKDefault2, CBDefault2, LUNADefault2 } from "./characters/Player2";

import Start from "./quarks/Start";

import Tornado from "./quarks/Tornado";
import DarkHall from "./quarks/DarkHall";
import Light from "./quarks/Light";
import Light1 from "./quarks/Light1";
import Earth from "./quarks/Earth";
import Ssafy from "./quarks/Ssafy";
import FireBall from "./quarks/FireBall";
import Explosion from "./quarks/Explosion";
import Lightning from "./quarks/Lightening";
import SnowStorm from "./quarks/SnowStorm";
import WindSword from "./quarks/WindSword";
import IceSpike from "./quarks/IceSpike";
import Gluttony from "./quarks/Gluttony";
import Particles from "./quarks/Particles";
import BgImg from "./characters/BgImg";

import { fitFov } from "@/utils/stage";
import "./Skills.css";

type props = {
  code: string;
  isMine: boolean;
  p1Character: string;
  p2Character: string;
  check: boolean;
  idx: number;
  handleIdx: () => void;
};

function Skills({
  code,
  isMine,
  p1Character,
  p2Character,
  check,
  idx,
  handleIdx,
}: //

// handleIdxChange,
props) {
  console.log("------");
  console.log(idx, "idx");
  console.log(code, "마법");
  console.log(isMine, "누구냐!!!!!!!!!!!!!!!!!!!!!1111");
  console.log("------");
  // 마법 시전 효과 시작
  const [isStart, setIsStart] = useState<boolean>(true);

  // 마법 사용
  const [isSpell, setIsSpell] = useState<boolean>(false);
  // camera
  const cameraNum = useRef<number>(2);
  // 현재턴

  const turn = useRef<number>(Number(isMine));

  console.log(turn, "누구 타임이냐");

  // check
  useEffect(() => {
    console.log(idx);
    console.log("idx가 변함!!!!");
  }, [idx]);

  const handleButton = () => {
    setIsStart(!isStart);
  };
  const handleSpell = () => {
    setIsSpell(!isSpell);
  };

  const selectCamera = (num: number) => {
    cameraNum.current = num;
  };

  console.log("=============================");
  console.log(isStart, "isStart in skills");
  console.log(isSpell, "isSpell in skills");
  console.log("=============================");

  return (
    <div className="box2">
      {/* 임시버튼 */}
      {/* <div>
        <button onClick={handleButton}>button</button>
      </div> */}
      <Canvas className="canvas">
        {/* <OrbitControls /> */}
        <ambientLight intensity={0.8 * Math.PI} />

        {/* 배경이미지 */}
        <BgImg position={[0, 0, 0]} />

        {/* 캐릭터 1P*/}
        {p1Character === "CB" && (
          <CBDefault1 position={[-5, -1, 0]} isSpell={isSpell} turn={isMine} />
        )}
        {p1Character === "AK" && (
          <AKDefault1 position={[-5, -1, 0]} isSpell={isSpell} turn={isMine} />
        )}
        {p1Character === "LUNA" && (
          <LUNADefault1
            position={[-5, -1, 0]}
            isSpell={isSpell}
            turn={isMine}
          />
        )}

        {/* 캐릭터 2P */}
        {p2Character === "CB" && (
          <CBDefault2 position={[5, -1, 0]} isSpell={isSpell} turn={isMine} />
        )}
        {p2Character === "AK" && (
          <AKDefault2 position={[5, -1, 0]} isSpell={isSpell} turn={isMine} />
        )}
        {p2Character === "LUNA" && (
          <LUNADefault2 position={[5, -1, 0]} isSpell={isSpell} turn={isMine} />
        )}

        {/* 마법 시전 이펙트 */}
        {isStart && (
          <>
            <Start
              handleButton={handleButton}
              handleSpell={handleSpell}
              isStart={isStart}
              turn={isMine}
            />
          </>
        )}
        {/* 여기서부터 실행되는 마법 */}
        {/* WIND */}
        {isSpell && code === "wind2" && (
          <WindSword
            handleIdx={handleIdx}
            handleSpell={handleSpell}
            selectCamera={selectCamera}
            turn={isMine}
            setIsStart={setIsStart}
          />
        )}
        {/* 남양의 폭풍 camera 0*/}
        {isSpell && code === "wind3" && (
          <>
            <Particles
              turn={isMine}
              parts={[
                { file: "storm.json", position: [4, -0.7, 0.3], scale: 1 },
                // 파일 안에서 위로 4.17만큼 떨어져 있어 그만큼 내린다
                { file: "tripletest.json", position: [1.2, -3.4, -0.5], scale: 0.5 },
              ]}
            />
            <Tornado
              handleIdx={handleIdx}
              handleSpell={handleSpell}
              isSpell={isSpell}
              selectCamera={selectCamera}
              turn={isMine}
              setIsStart={setIsStart}
            />
          </>
        )}
        {/* 번개 camera 1*/}
        {isSpell && (code === "wind1") && (
          <>
            <Lightning
              handleIdx={handleIdx}
              handleSpell={handleSpell}
              isSpell={isSpell}
              selectCamera={selectCamera}
              turn={isMine}
              setIsStart={setIsStart}
            />
          </>
        )}
        {/* WATER */}
        {isSpell &&
          (code === "water1" || code === "water3") && (
            <>
              <Particles
                turn={isMine}
                parts={[{ file: "permafrost.json", position: [4, -0.8, 0.3], scale: 1 }]}
              />
              <SnowStorm
                handleIdx={handleIdx}
                handleSpell={handleSpell}
                isSpell={isSpell}
                selectCamera={selectCamera}
                turn={isMine}
                setIsStart={setIsStart}
              />
            </>
          )}
        {isSpell && code === "water2" && (
          <IceSpike
            handleIdx={handleIdx}
            handleSpell={handleSpell}
            selectCamera={selectCamera}
            turn={isMine}
            setIsStart={setIsStart}
          />
        )}
        {/* FIRE */}
        {isSpell && code === "fire1" && (
          <FireBall
            handleIdx={handleIdx}
            handleSpell={handleSpell}
            isSpell={isSpell}
            selectCamera={selectCamera}
            turn={isMine}
            setIsStart={setIsStart}
            file="fireball.json"
            hasMuzzle
          />
        )}
        {isSpell && code === "fire2" && (
          <Explosion
            handleIdx={handleIdx}
            handleSpell={handleSpell}
            selectCamera={selectCamera}
            turn={isMine}
            setIsStart={setIsStart}
          />
        )}
        {isSpell && code === "fire3" && (
          <FireBall
            handleIdx={handleIdx}
            handleSpell={handleSpell}
            isSpell={isSpell}
            selectCamera={selectCamera}
            turn={isMine}
            setIsStart={setIsStart}
            file="doublefireball.json"
          />
        )}
        {/* EARTH */}
        {isSpell && code === "earth1" && (
          <>
            <Ssafy
              handleIdx={handleIdx}
              handleSpell={handleSpell}
              isSpell={isSpell}
              selectCamera={selectCamera}
              turn={isMine}
              setIsStart={setIsStart}
            />
          </>
        )}
        {isSpell && code === "earth2" && (
          <Earth
            handleIdx={handleIdx}
            handleSpell={handleSpell}
            selectCamera={selectCamera}
            turn={isMine}
            setIsStart={setIsStart}
          />
        )}
        {/* LIGHT */}
        {isSpell && code === "light1" && (
          <>
            <Light
              handleIdx={handleIdx}
              handleSpell={handleSpell}
              isSpell={isSpell}
              selectCamera={selectCamera}
              turn={isMine}
              setIsStart={setIsStart}
            />
          </>
        )}
        {isSpell && code === "light2" && (
          <Light1
            handleIdx={handleIdx}
            handleSpell={handleSpell}
            selectCamera={selectCamera}
            turn={isMine}
            setIsStart={setIsStart}
          />
        )}
        {/* DARK */}
        {/* 무광의 심연 */}
        {isSpell && code === "dark1" && (
          <>
            <Particles
              turn={isMine}
              parts={[{ file: "lightless.json", position: [3.9, -0.95, 0.1], scale: 1 }]}
            />
            <DarkHall
              handleIdx={handleIdx}
              handleSpell={handleSpell}
              isSpell={isSpell}
              selectCamera={selectCamera}
              turn={isMine}
              setIsStart={setIsStart}
            />
          </>
        )}
        {isSpell && code === "dark2" && (
          <Gluttony
            handleIdx={handleIdx}
            handleSpell={handleSpell}
            selectCamera={selectCamera}
            turn={isMine}
            setIsStart={setIsStart}
          />
        )}
        {/* 카메라 */}
        <MyCamera
          isStart={isStart}
          isSpell={isSpell}
          cameraNum={cameraNum}
          turn={isMine}
        />
      </Canvas>
    </div>
  );
}

export default Skills;

// 카메라
type MyCameraProps = {
  isStart: boolean;
  isSpell: boolean;
  cameraNum: React.RefObject<number>;
  turn: boolean;
};

function MyCamera({ isStart, isSpell, cameraNum, turn }: MyCameraProps) {
  const [position, setPosition] = useState<THREE.Vector3>(new THREE.Vector3());
  const [fov, setFov] = useState<number>(0);

  // player1
  useEffect(() => {
    if (turn) {
      if (cameraNum.current === 0) {
        // 카메라 이동(처음만 확대) 0
        if (isStart) {
          setPosition(new THREE.Vector3(-5, 0, 5));
          // 확대
          setFov(30);
        } else if (!isStart) {
          setPosition(new THREE.Vector3(0, 0, 5));
          setFov(75);
        }
      } else if (cameraNum.current === 1) {
        //카메라 이동(축소했다가 확대) 1
        if (isStart) {
          setPosition(new THREE.Vector3(-5, 0, 5));
          // 확대
          setFov(30);
        } else if (!isStart && isSpell) {
          setPosition(new THREE.Vector3(0, 0, 5));
          setFov(75);
          setTimeout(() => {
            setPosition(new THREE.Vector3(5, 0, 5));
            setFov(30);
          }, 1500);
        } else if (!isStart && !isSpell) {
          setPosition(new THREE.Vector3(0, 0, 5));
          setFov(75);
        }
      } else if (cameraNum.current === 2) {
        //카메라 이동(직선으로 이동) 2
        if (isStart) {
          setPosition(new THREE.Vector3(-5, 0, 5));
          // 확대
          setFov(30);
        } else if (!isStart && isSpell) {
          setTimeout(() => {
            setPosition(new THREE.Vector3(5, 0, 5));
            setFov(30);
          }, 1500);
        } else if (!isStart && !isSpell) {
          setPosition(new THREE.Vector3(0, 0, 5));
          setFov(75);
        }
      } else if (cameraNum.current === 3) {
        //카메라 이동(위로 올라갔다 내려오기)
        if (isStart) {
          setPosition(new THREE.Vector3(-5, 0, 5));
          // 확대
          setFov(30);
        } else if (!isStart && isSpell) {
          setPosition(new THREE.Vector3(-1.5, 3, 5));
          setFov(20);
          setTimeout(() => {
            setPosition(new THREE.Vector3(5, 0, 5));
            setFov(30);
          }, 1200);
        } else if (!isStart && !isSpell) {
          setPosition(new THREE.Vector3(0, 0, 5));
          setFov(75);
        }
      }
    }
  }, [cameraNum, isStart, isSpell, turn]);

  // player2
  useEffect(() => {
    if (!turn) {
      if (cameraNum.current === 0) {
        // 카메라 이동(처음만 확대) 0
        if (isStart) {
          setPosition(new THREE.Vector3(5, 0, 5));
          // 확대
          setFov(30);
        } else if (!isStart) {
          setPosition(new THREE.Vector3(0, 0, 5));
          setFov(75);
        }
      } else if (cameraNum.current === 1) {
        //카메라 이동(축소했다가 확대) 1
        if (isStart) {
          setPosition(new THREE.Vector3(5, 0, 5));
          // 확대
          setFov(30);
        } else if (!isStart && isSpell) {
          setPosition(new THREE.Vector3(0, 0, 5));
          setFov(75);
          setTimeout(() => {
            setPosition(new THREE.Vector3(-5, 0, 5));
            setFov(30);
          }, 1500);
        } else if (!isStart && !isSpell) {
          setPosition(new THREE.Vector3(0, 0, 5));
          setFov(75);
        }
      } else if (cameraNum.current === 2) {
        //카메라 이동(직선으로 이동) 2
        if (isStart) {
          setPosition(new THREE.Vector3(5, 0, 5));
          // 확대
          setFov(30);
        } else if (!isStart && isSpell) {
          setTimeout(() => {
            setPosition(new THREE.Vector3(-5, 0, 5));
            setFov(30);
          }, 1500);
        } else if (!isStart && !isSpell) {
          setPosition(new THREE.Vector3(0, 0, 5));
          setFov(75);
        }
      } else if (cameraNum.current === 3) {
        //카메라 이동(위로 올라갔다 내려오기)
        if (isStart) {
          setPosition(new THREE.Vector3(5, 0, 5));
          // 확대
          setFov(30);
        } else if (!isStart && isSpell) {
          setPosition(new THREE.Vector3(2, 3, 5));
          setFov(20);
          setTimeout(() => {
            setPosition(new THREE.Vector3(-5, 0, 5));
            setFov(30);
          }, 1200);
        } else if (!isStart && !isSpell) {
          setPosition(new THREE.Vector3(0, 0, 5));
          setFov(75);
        }
      }
    }
  }, [turn, cameraNum, isStart, isSpell]);

  // 16:9 화면에서의 시야각. 실제 시야각은 화면 비율에 맞춰 넓힌다
  const currentFov = useRef<number>(75);

  useFrame(({ camera, size }, delta) => {
    // 화면 주사율과 상관없이 60Hz 에서와 같은 속도로 움직인다
    const ratio = 1 - 0.98 ** (delta * 60);
    camera.position.lerp(position, ratio);

    if (camera instanceof THREE.PerspectiveCamera) {
      currentFov.current = THREE.MathUtils.lerp(currentFov.current, fov, ratio);
      camera.fov = fitFov(currentFov.current, size.width / size.height);
    }
    camera.updateProjectionMatrix();
  });

  return <perspectiveCamera fov={fov} />;
}
