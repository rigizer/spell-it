import { useContext } from 'react';

import { MusicContext } from '@/store/music';
import soundOff from '@/assets/ui/soundOff.png';
import soundOn from '@/assets/ui/soundOn.png';
import './Lobby.css';

const SoundBtn = () => {
  const { bgmOn, setBgmOn, stop } = useContext(MusicContext);
  const soundToggle = () => {
    setBgmOn(!bgmOn);
    if (bgmOn) stop();
  };

  return (
    <button type="button" className="plain-btn sound-btn" aria-label="배경음악" aria-pressed={bgmOn} onClick={soundToggle}>
      <img src={bgmOn ? soundOn : soundOff} alt="" />
    </button>
  );
};

export default SoundBtn;
