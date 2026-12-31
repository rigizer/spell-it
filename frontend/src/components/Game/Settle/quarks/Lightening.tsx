import { useEffect, useLayoutEffect, useRef } from "react";
import { useFrame, useThree } from "@react-three/fiber";
import { Sprite, SpriteMaterial } from "three";
import * as THREE from "three";
import { useDispatch } from "react-redux";
import { settleActions } from "@/store/settle";
import { createTimers } from '@/utils/timers';

interface Props {
  handleSpell: () => void;
  isSpell: boolean;
  selectCamera: (num: number) => void;
  turn: boolean;
	handleIdx:()=> void
	setIsStart:(item:boolean)=> void
}

const Lightning: React.FC<Props> = ({
  handleSpell,
  isSpell,
  selectCamera,
  turn,
	handleIdx,
	setIsStart
}: Props) => {
  const { size } = useThree();
  const sceneRef = useRef<THREE.Group>(null);
  const lightningRef = useRef<Sprite | null>(null);
	const dispatch = useDispatch();

  useLayoutEffect(() => {
    const scene = sceneRef.current;
    selectCamera(0);
    if (scene) {
      const textureLoader = new THREE.TextureLoader();
      const texture = textureLoader.load("/models/spark_05.png");
      console.log(texture);

      const color1 = new THREE.Color("#ffffff");
      const color2 = new THREE.Color("#ffff00");
      const mixRatio = 0.5; // 두 색상의 비율
      const mixedColor = new THREE.Color().lerpColors(color1, color2, mixRatio);

      const material = new SpriteMaterial({
        map: texture,
        color: mixedColor,
        blending: THREE.AdditiveBlending,
        fog: true,
      });
      const sprite = new Sprite(material);
      sprite.scale.set(10, 10, 1);

      sprite.position.set(0, 0, -50);
      lightningRef.current = sprite;
      scene.add(sprite);
    }
  }, [size]);

  useFrame((state, delta) => {
    const lightning = lightningRef.current;
    if (lightning) {
      if (turn) {
        const x = Math.random() * 20;
				const y = Math.random() * 20 - 10;
				lightning.position.set(x, y, 0.1);
	
				const opacity = Math.max(0.2 - state.clock.elapsedTime * 0.3, 1);
				lightning.material.opacity = opacity;
      } else {
				const x = Math.random() * -20;
				const y = Math.random() * 20 - 10;
				lightning.position.set(x, y, 0.1);
	
				const opacity = Math.max(0.2 - state.clock.elapsedTime * 0.3, 1);
				lightning.material.opacity = opacity;
			}
    }
  });

	useEffect(()=> {
		setTimeout(() => {
			handleIdx()
      handleSpell();
			setIsStart(true)
		}, 4500);
	},[])


  // 스킬이 끝나거나 화면을 벗어나면 겹쳐 재생 중인 소리까지 모두 멈춘다
  useEffect(() => {
    if (!isSpell) return;
    const timers = createTimers();
    const sounds: HTMLAudioElement[] = [];
    const interval = timers.every(() => {
      const sound = new Audio("/bgm/thunder.mp3");
      sounds.push(sound);
      sound.play().catch((error) => console.log("효과음 재생 중단", error));
    }, 500);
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

export default Lightning;
