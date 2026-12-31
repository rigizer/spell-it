import {useEffect, useState} from 'react'
import { useSelector } from "react-redux";

import { RootState } from '@/store'
import { AttackType } from '@/utils/Types'
import { createTimers } from '@/utils/timers'

import './Spell.css'
import Timer from "@/components/Game/Items/Timer";
import ProfileHp from "../Items/ProfileHp";
import { assetImage } from '@/utils/assets';

const OtherCombo = ({ attack }: { attack: AttackType }) => {
  // 화면 띄우는 용
  const p1Character = useSelector((state: RootState) => state.player.p1!.gameCharacterEntity.englishName);
  const p2Character = useSelector((state: RootState) => state.player.p2!.gameCharacterEntity.englishName);
  const defaultHP = useSelector((state: RootState) => (state.attack.defaultHp));
  const p1Hp = useSelector((state: RootState) => (state.player.p1!.hp));
  const p2Hp = useSelector((state: RootState) => (state.player.p2!.hp));
  const p1Level = useSelector((state: RootState) => (state.player.p1!.level));
  const p2Level = useSelector((state: RootState) => (state.player.p2!.level));
  const attackCardList = useSelector((state: RootState) => state.game.attacks);

  const p1HpStyle = {
    width: `${p1Hp / defaultHP * 385}px`,
    backgroundColor: p1Hp > 100 ? '#FFF500' : '#FF0000',
  }
  const p2HpStyle = {
    width: `${p2Hp / defaultHP * 385}px`,
    backgroundColor: p2Hp > 100 ? '#FFF500' : '#FF0000',
  }


  // 타이머
  const [sec, setSec] = useState<number>(5);

  useEffect(() => {
    const timers = createTimers();
    const countdown = timers.every(() => setSec(sec => sec - 1), 1000);
    timers.after(() => clearInterval(countdown), 5000);
    return timers.clear;
  }, [])

    return (
      <div className="attack-bg">
        <div className="attack-top-items">
          <div className="first-hp-box">
            <ProfileHp character={p1Character} level={p1Level}></ProfileHp>
            <div className="first-hp-bar" style={p1HpStyle}></div>
          </div>
          <Timer time={sec}></Timer>
          <div className="second-hp-box">
            <ProfileHp character={p2Character} level={p2Level}></ProfileHp>
            <div className="second-hp-bar" style={p2HpStyle}></div>
          </div>
        </div>

        <div className="attack-bottom-itmes">
          <div style={{ display: "flex", flexDirection: "column" }}>
            <div style={{ display: "inline-flex" }}>
              {attackCardList.map(
                (card: AttackType, idx: number) =>
                  card.isMine && (
                    <img
                      style={{ width: "150px", height: "150px" }}
                      className={`effectImgTag-${idx} hiddenEffect`}
                      key={idx}
                      src={assetImage(`effect/${card.card.code}.png`)}
                      alt=""
                    />
                  )
              )}
            </div>
            {attack.isMine && (
              <img
                className="myCharacter"
                style={{ width: "400px" }}
                src={assetImage(`character/${p2Character}_attack.png`)}
                alt=""
              />
            )}
          </div>
          <div className="SpellandBar">
            <div className="SpellBox">
              <img
                style={{ width: 800, height: 400 }}
                src={assetImage('InGame/SpellBox.png')}
                alt=""
              />
              <div id="origin">
                <div>
                  <img
                    className="characterComboImg"
                    src={assetImage(`character/${p2Character}_combo.png`)}
                    alt=""
                  />
                  <div className="prior">
                    <div>COMBO!!</div>
                    <div>상대가 추가영창을 합니다.</div>
                  </div>
                </div>
              </div>
            </div>
            <div className="spell-bar-box">
              <img
                src={assetImage('InGame/SkillBar.png')}
                alt=""
                style={{ width: "100%", height: "140px" }}
              />
              <div className="cardList">
                {attackCardList.map(
                  (card: AttackType, idx: number) =>
                    !card.isMine && (
                      <img
                        style={{ width: "100px", margin: "10px" }}
                        key={idx}
                        src={assetImage(`card/icon/${card.card.code}.png`)}
                        alt=""
                      />
                    )
                )}
              </div>
            </div>
          </div>
          <div style={{ display: "flex", flexDirection: "column" }}>
            <div style={{ display: "inline-flex" }}>
              {attackCardList.map(
                (card: AttackType, idx: number) =>
                  !card.isMine && (
                    <img
                      style={{ width: "150px", height: "150px" }}
                      className={`effectImgTag-${idx} hiddenEffect`}
                      key={idx}
                      src={assetImage(`effect/${card.card.code}.png`)}
                      alt=""
                    />
                  )
              )}
            </div>
            {!attack.isMine && (
              <img
                className="yourCharacter"
                style={{ width: "400px" }}
                src={assetImage(`character/${p2Character}_attack.png`)}
                alt=""
              />
            )}
          </div>
        </div>
      </div>
    );
}

export default OtherCombo;