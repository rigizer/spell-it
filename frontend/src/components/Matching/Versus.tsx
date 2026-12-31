import { useEffect, useState } from "react"
import { useSelector } from "react-redux"

import { RootState } from "@/store/";
import { Sound } from '@/store/music';

import CoinFlipper from './CoinFlipper'

import './Versus.css'
import MatchFrame_blue from '../../assets/ui/match-frame-blue.png'
import MatchFrame_red from '../../assets/ui/match-frame-red.png'
import VS from '../../assets/ui/VS.png'
import { assetImage } from '@/utils/assets';
import { createTimers } from '@/utils/timers';

const Versus = () => {

  const [coin, setCoin] = useState(false);

  const coinHandler = () => {
    setCoin(true)
  }
  
  useEffect(()=>{
    const timers = createTimers();
    timers.after(()=>{
      versus()
    }, 1000)
    timers.after(coinHandler, 3000)
    return timers.clear;
  },[])

  const p1 = useSelector((state: RootState) => state.player.p1);
  const p2 = useSelector((state: RootState) => state.player.p2);
  
  // Sound Effect 
  const { versus, versusOpt } = Sound();
  
  return (
    <div>
      <div className="flex-container">
        <div className="player leftSlider">
          <img src={assetImage(`character/${p1?.gameCharacterEntity.englishName}_win.png`)} alt="1P-character"/>
          <div className="player-info">
            <img src={MatchFrame_red} alt="1P"/>
            <div className="player1">
              <div className="upper-info">
                <div>
                  { p1?.winCount }승
                </div>
                <div>
                  { p1?.nickname }
                </div>
              </div>
              { p1?.profileMsg }
            </div>
          </div>
        </div>

        <img src={VS} alt="vs" className="vs"/>

        <div className="player rightSlider">
          <img src={assetImage(`character/${p2?.gameCharacterEntity.englishName}_win.png`)} alt="2P-character"/>
          <div className="player-info">
            <img src={MatchFrame_blue} alt="2P"/>
            <div className="player2">
              <div className="upper-info">
                <div>
                  { p2?.nickname }
                </div>
                <div>
                  { p2?.winCount }승
                </div>
              </div>
              { p2?.profileMsg }
            </div>
          </div>
        </div>
      </div>
      <div className="coin-flipper">
        {coin && <CoinFlipper coin={p1?.isFirst}/>}
      </div>
    </div>
  )
  }
  export default Versus;