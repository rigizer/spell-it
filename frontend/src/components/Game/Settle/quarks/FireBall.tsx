import { useEffect, useLayoutEffect, useRef } from "react";
import { useFrame } from "@react-three/fiber";
import { BatchedRenderer, QuarksLoader } from "@/utils/quarks";
import { Group } from "three";
import type { ParticleEmitter, ParticleSystem } from "three.quarks";
import { createTimers } from '@/utils/timers';
import { playEffect } from '@/utils/effectSound';


interface Props {
  handleSpell: () => void;
  isSpell: boolean;
  selectCamera: (num: number) => void;
  turn: boolean;
	handleIdx:()=> void
	setIsStart:(item:boolean)=> void
  file: string;
  hasMuzzle?: boolean; // 쏠 때마다 손끝에서 불꽃이 튄다
}

const FireBall: React.FC<Props> = ({
  handleSpell,
  isSpell,
  selectCamera,
  turn,
	handleIdx,
	setIsStart,
  file,
  hasMuzzle,
}: Props) => {
  const sceneRef = useRef<Group>(null);
  const batchSystemRef = useRef<BatchedRenderer | null>(null);
  const muzzle = useRef<ParticleSystem[]>([]);



  // scene 렌더링
  useLayoutEffect(() => {
    selectCamera(2);
    const scene = sceneRef.current;
    const batchSystem = new BatchedRenderer();
    batchSystemRef.current = batchSystem;
    if (scene) {
      scene.add(batchSystem);

      const loader = new QuarksLoader();
      loader.setCrossOrigin("");
      loader.load(`/models/skilljson/game/${file}`, (obj) => {
        obj.traverse((child) => {
          if (child.type === "ParticleEmitter") {
            batchSystem.addSystem((child as any).system);
          }
        });
        if (turn) {
          obj.position.set(-2, 0, 0);
        } else {
          obj.position.set(2, 0, 0);
          obj.rotation.set(0, Math.PI, 0);
        }
        obj.name = "light"; // obj의 이름을 설정합니다.
        scene.add(obj);
      });
      if (hasMuzzle) {
        loader.load("/models/skilljson/game/muzzle.json", (obj) => {
          obj.traverse((child) => {
            if (child.type !== "ParticleEmitter") return;
            const system = (child as ParticleEmitter).system as ParticleSystem;
            batchSystem.addSystem(system);
            muzzle.current.push(system);
          });
          obj.position.set(turn ? -4.2 : 4.2, 0, 0.3);
          if (!turn) obj.rotation.y = Math.PI;
          obj.scale.setScalar(0.6);
          scene.add(obj);
        });
      }
    }
  }, []);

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
          const maxX = 7;
          const minX = -5;
          const speed = 15;
          const deltaPosition = speed * delta;
          const movementCount = 5;
          let currentCount = 0;

          obj.position.setX(Math.min(obj.position.x + deltaPosition, maxX));
          if (obj.position.x >= maxX) {
            currentCount++;
            muzzle.current.forEach((system) => system.restart());
            obj.position.setX(minX);
            if (currentCount === movementCount) {
              // Stop
            }
          }
        } else {
          const maxX = 7;
          const minX = -5;
          const speed = 15;
          const deltaPosition = speed * delta;
          const movementCount = 5;
          let currentCount = 0;

          obj.position.setX(Math.max(obj.position.x - deltaPosition, minX));
          if (obj.position.x <= minX) {
            currentCount++;
            muzzle.current.forEach((system) => system.restart());
            obj.position.setX(maxX);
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
			handleIdx()
      handleSpell();
			setIsStart(true)
    }, 4500);
  }, []);

  useEffect(() => {
    let sound: HTMLAudioElement | null = null;
    const timers = createTimers();
    if (isSpell) {
      const test = timers.every(() => {
        sound = playEffect("/bgm/fireball.mp3");
      }, 1200);
      timers.after(() => {
        clearInterval(test);
        sound = null;
      }, 4000);
    }

    return () => {
      timers.clear();
      if (sound) {
        sound.pause();
        sound.currentTime = 0;
      }
    };
  }, [isSpell]);

  return (
    <>
      <group ref={sceneRef} />
    </>
  );
};

export default FireBall;
