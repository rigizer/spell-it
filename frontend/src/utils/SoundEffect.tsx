import useSound from 'use-sound';
import CardFlip from '@/assets/soundeffect/CardFlip.mp3';


function SE(src:string) {
  const [play] = useSound(src)
  if (src === CardFlip) {
    return play()
  }
}

export default SE;
