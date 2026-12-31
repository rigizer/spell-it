import { useEffect, useLayoutEffect, useRef } from "react";
import { useFrame } from "@react-three/fiber";
import { BatchedRenderer, QuarksLoader } from "@/utils/quarks";
import { Group } from "three";
import type { ParticleEmitter, ParticleSystem } from "three.quarks";
import { createTimers } from '@/utils/timers';
import { playEffect } from '@/utils/effectSound';

export interface SpellProps {
  handleSpell: () => void;
  selectCamera: (num: number) => void;
  turn: boolean;
  handleIdx: () => void;
  setIsStart: (item: boolean) => void;
}

interface Part {
  file: string;
  position: [number, number, number]; // 1P 가 쓸 때의 위치. 2P 가 쓰면 좌우를 뒤집는다
  scale: number;
  repeat?: number; // 한 번 터지고 끝나는 효과를 다시 터뜨리는 간격(초)
}

interface Props extends SpellProps {
  parts: Part[];
  camera: number;
  duration: number; // 두 사람의 화면에서 같아야 정산 순서가 맞는다
  sound: string;
  soundInterval?: number; // 없으면 한 번만 재생한다
}

const START_DELAY = 1;

/** 맞는 사람 자리에서 일어나는 마법 */
const TargetSpell = ({
  handleSpell, selectCamera, turn, handleIdx, setIsStart,
  parts, camera, duration, sound, soundInterval,
}: Props) => {
  const sceneRef = useRef<Group>(null);
  const batchSystemRef = useRef<BatchedRenderer | null>(null);
  const bursts = useRef<{ systems: ParticleSystem[]; repeat: number; next: number }[]>([]);
  const elapsed = useRef(0);

  useLayoutEffect(() => {
    selectCamera(camera);
    const scene = sceneRef.current;
    if (!scene) return;
    const batchSystem = new BatchedRenderer();
    batchSystemRef.current = batchSystem;
    scene.add(batchSystem);

    const loader = new QuarksLoader();
    parts.forEach(({ file, position: [x, y, z], scale, repeat }) => {
      loader.load(`/models/skilljson/game/${file}`, (obj) => {
        const systems: ParticleSystem[] = [];
        obj.traverse((child) => {
          if (child.type !== "ParticleEmitter") return;
          const system = (child as ParticleEmitter).system as ParticleSystem;
          systems.push(system);
          batchSystem.addSystem(system);
        });
        obj.position.set(turn ? x : -x, y, z);
        if (!turn) obj.rotation.y = Math.PI;
        obj.scale.setScalar(scale);
        scene.add(obj);
        if (repeat) bursts.current.push({ systems, repeat, next: Math.max(elapsed.current, START_DELAY) + repeat });
      });
    });
  }, []);

  useFrame((_, delta) => {
    elapsed.current += delta;
    if (elapsed.current < START_DELAY) return;
    bursts.current.forEach((burst) => {
      if (elapsed.current < burst.next) return;
      burst.next += burst.repeat;
      burst.systems.forEach((system) => system.restart());
    });
    batchSystemRef.current?.update(delta);
  });

  useEffect(() => {
    setTimeout(() => {
      handleIdx();
      handleSpell();
      setIsStart(true);
    }, duration);
  }, []);

  useEffect(() => {
    const timers = createTimers();
    const sounds: HTMLAudioElement[] = [];
    const play = () => sounds.push(playEffect(sound));
    timers.after(() => {
      play();
      if (soundInterval) timers.every(play, soundInterval);
    }, soundInterval ? START_DELAY * 1000 : 0);
    return () => {
      timers.clear();
      sounds.forEach((audio) => audio.pause());
    };
  }, []);

  return <group ref={sceneRef} />;
};

export default TargetSpell;
