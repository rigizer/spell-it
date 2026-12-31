import { useLayoutEffect, useRef, useEffect } from "react";
import { useFrame, useThree } from "@react-three/fiber";
import { BatchedRenderer, QuarksLoader } from "@/utils/quarks";
import { Group } from "three";
import * as THREE from "three";
import { useDispatch } from "react-redux";
import { settleActions } from "@/store/settle";
import { createTimers } from '@/utils/timers';

interface Props {
  handleSpell: () => void;
  isSpell: boolean;
  selectCamera: (num: number) => void;
  turn: boolean;
  handleIdx: () => void;
  setIsStart: (item: boolean) => void;
}

const Light: React.FC<Props> = ({
  handleSpell,
  isSpell,
  selectCamera,
  turn,
  handleIdx,
  setIsStart,
}: Props) => {
  const { size } = useThree();
  const sceneRef = useRef<Group>(null);
  const batchSystemRef = useRef<BatchedRenderer | null>(null);

  // scene 렌더링
  useLayoutEffect(() => {
    selectCamera(3);
    const scene = sceneRef.current;
    const batchSystem = new BatchedRenderer();
    batchSystemRef.current = batchSystem;
    if (scene) {
      scene.add(batchSystem);

      const loader = new QuarksLoader();
      loader.setCrossOrigin("");
      loader.load("/models/skilljson/light.json", (obj) => {
        obj.traverse((child) => {
          if (child.type === "ParticleEmitter") {
            batchSystem.addSystem((child as any).system);
          }
        });
        if (turn) {
          obj.position.set(-4, 0, 0);
        } else {
          obj.position.set(4, 0, 0);
        }
        obj.scale.set(0.2, 0.2, 0.2);
        obj.name = "light"; // obj의 이름을 설정합니다.
        scene.add(obj);
      });
    }
  }, [size]);

  // scene 애니메이션
  useFrame((state, delta) => {
    const batchSystem = batchSystemRef.current;
    setTimeout(() => {
      if (batchSystem) {
        batchSystem.update(delta);
      }
    }, 1000);

    // obj 애니메이션
    const scene = sceneRef.current;
    if (scene) {
      const obj = scene.getObjectByName("light");
      if (obj) {
        if (turn) {
          const start = new THREE.Vector3(-20, 10, -20);
          const end = new THREE.Vector3(3, -0.5, 0.3);
          const speed = 29;
          const deltaPosition = speed * delta;
          const movementCount = 5;
          let currentCount = 0;

          obj.position.addScaledVector(
            end.clone().sub(start).normalize(),
            deltaPosition
          );
          if (obj.position.x >= end.x) {
            currentCount++;
            obj.position.copy(start);
            if (currentCount === movementCount) {
              // Stop
            }
          }
        } else {
          const start = new THREE.Vector3(15, 10, -20);
          const end = new THREE.Vector3(-7, -0.5, 0.3);
          const speed = 29;
          const deltaPosition = speed * delta;
          const movementCount = 5;
          let currentCount = 0;

          obj.position.addScaledVector(
            end.clone().sub(start).normalize(),
            deltaPosition
          );
          if (obj.position.x <= end.x) {
            currentCount++;
            obj.position.copy(start);
            if (currentCount === movementCount) {
              // Stop
            }
          }
        }
      }
    }
  });

  useEffect(() => {
    setTimeout(() => {
      handleIdx();
      handleSpell();
      setIsStart(true);
    }, 4500);
  }, []);

  // 스킬이 끝나거나 화면을 벗어나면 겹쳐 재생 중인 소리까지 모두 멈춘다
  useEffect(() => {
    if (!isSpell) return;
    const timers = createTimers();
    const sounds: HTMLAudioElement[] = [];
    const interval = timers.every(() => {
      const sound = new Audio("/bgm/light.mp3");
      sounds.push(sound);
      sound.play().catch((error) => console.log("효과음 재생 중단", error));
    }, 1200);
    timers.after(() => clearInterval(interval), 4000);

    return () => {
      timers.clear();
      sounds.forEach((sound) => sound.pause());
    };
  }, [isSpell]);

  return (
    <>
      <group ref={sceneRef} />
    </>
  );
};

export default Light;
