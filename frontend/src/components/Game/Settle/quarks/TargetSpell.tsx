import { useEffect, useLayoutEffect } from "react";
import { createTimers } from '@/utils/timers';
import { playEffect } from '@/utils/effectSound';
import Particles, { START_DELAY, type Part } from "./Particles";

export interface SpellProps {
  handleSpell: () => void;
  selectCamera: (num: number) => void;
  turn: boolean;
  handleIdx: () => void;
  setIsStart: (item: boolean) => void;
}

interface Props extends SpellProps {
  parts: Part[];
  camera: number;
  duration: number; // 두 사람의 화면에서 같아야 정산 순서가 맞는다
  sounds: string[];
  soundInterval?: number; // 없으면 한 번만 재생한다
}

/** 맞는 사람 자리에서 일어나는 마법 */
const TargetSpell = ({
  handleSpell, selectCamera, turn, handleIdx, setIsStart,
  parts, camera, duration, sounds, soundInterval,
}: Props) => {
  useLayoutEffect(() => selectCamera(camera), []);

  useEffect(() => {
    setTimeout(() => {
      handleIdx();
      handleSpell();
      setIsStart(true);
    }, duration);
  }, []);

  useEffect(() => {
    const timers = createTimers();
    const playing: HTMLAudioElement[] = [];
    const play = () => playing.push(...sounds.map((sound) => playEffect(sound)));
    timers.after(() => {
      play();
      if (soundInterval) timers.every(play, soundInterval);
    }, soundInterval ? START_DELAY * 1000 : 0);
    return () => {
      timers.clear();
      playing.forEach((audio) => audio.pause());
    };
  }, []);

  return <Particles parts={parts} turn={turn} />;
};

export default TargetSpell;
