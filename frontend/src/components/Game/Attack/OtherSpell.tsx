import { useState, useEffect, useContext, useRef, type ReactElement } from "react";
import { AttackType, CardType } from '@/utils/Types'
import { useDispatch, useSelector } from "react-redux";

import { RootState } from '@/store'
import { WebSocketContext } from '@/store/websocket'

import './Spell.css'
import Timer from "@/components/Game/Items/Timer";
import { gameActions } from "@/store/game";
import ProfileHp from "../Items/ProfileHp";
import Particle from "../../Test/Particle"
import { assetImage } from '@/utils/assets';
import { createTimers } from '@/utils/timers';

interface Spell {
    name: string;
    content: string;
    time: number;
}

const OtherSpell = ({attack, idx}: {attack: AttackType, idx: number}) => {
  const dispatch = useDispatch();
  const { send } = useContext(WebSocketContext);

  const roomId = useSelector((state: RootState) => state.room.roomId)
  const memberId = useSelector((state: RootState) => state.user.id)
  const p1Character = useSelector((state: RootState) => state.player.p1!.gameCharacterEntity.englishName);
  const p2Character = useSelector((state: RootState) => state.player.p2!.gameCharacterEntity.englishName);
  const p2nickname = useSelector((state: RootState) => state.player.p2!.nickname);

  const comboTurn = useSelector((state: RootState) => state.game.comboTurn)
  const attackCardList = useSelector((state: RootState) => state.game.attacks);
  const p1Combo = useSelector((state: RootState) => (state.settle.p1Combo))

  const p1Level = useSelector((state: RootState) => (state.player.p1!.level));
  const p2Level = useSelector((state: RootState) => (state.player.p2!.level));

  const [showReady, setShowReady] = useState(false);
  const [showStart, setShowStart] = useState(false);

  const transIdx = useSelector((state: RootState) => state.attack.transcriptIdx);

  console.log('attack ', attack)
  console.log('spell ', attack.card.spell)
  

  const [spanEl, setSpanEl] = useState<ReactElement[]>([]);
  const reg = /[~!@#$%^&*()_|+\-=?;:'",.<>\{\}\[\]\\\/ ]/gim;


  const spanList: ReactElement[] = [];

  // 타이머 띄우기
  // const sec = useRef<number>(attack.card.cost);
  const [sec, setSec] = useState<number>(0);

  // 이번 턴의 전체 공격 카드 수
  const attacks = useSelector((state: RootState) => (state.game.attacks));
  // const card = attack.card
  // const isMine = attack.isMine
  
  // // 주문 버튼 클릭시 음성 인식 시작
  const handleClick = (attack: AttackType, timers: ReturnType<typeof createTimers>) => {
    const isMine = attack.isMine
    const card = attack.card
  
    let spellLength = 0; // 띄어쓰기 제거한 주문의 길이
    for (let i = 0; i < card.spell.length; i++) {
      let spanClassName = `spell`;
        if (!card.spell[i].match(reg)) {
        spellLength++;
        spanClassName = `spell-${spellLength - 1}`;
        }
        // if (card.spell[i] != reg) {
        // }
        const newSpanEl = <span key={i} id={spanClassName}>{card.spell[i]}</span>; // spanEl에 id 값 넣어주기
        spanList.push(newSpanEl);
    }
    setSpanEl(spanList);
    

    setSec(card.cost);

    // 타이머
    const interval = timers.every(() => {
        setSec(sec => sec-1);
        // sec.current -= 1;
        console.log('============')
        console.log('sec : ', sec)
        console.log('============')

      }, 1000)

    // 주문 제한 시간 흐른 후 음성인식 종료
    timers.after(() => {
        clearInterval(interval);

        ///////////////////////////// 콤보 체크 /////////////////////////////
        // if (idx + 1 === attacks.length) {
        //   send({
        //     event: 'defenseTurn',
        //     roomId: roomId,
        //     memberId: memberId,
        //     data: {combo: p1Combo}
        //   })
        // } else {
        //   dispatch(gameActions.setIdx())
        // }

        // console.log('SpeechRecognition end!')
        // setSpanEl([]);
        timers.after(() => {
          // dispatch(gameActions.setIdx())  // 다음 주문 영창으로 넘어가는 인터벌
          setSpanEl([]);
        }, 2000);

    }, card.cost*1000);
      
  };

  useEffect(()=>{
    const timers = createTimers();
    setShowReady(true);
    timers.after(() => {
      setShowReady(false);
      setShowStart(true);
      timers.after(() => {
        setShowStart(false);
        handleClick(attack, timers);
      }, 1200)
    }, 2000)
    return timers.clear;
  }, [attack])

  useEffect(() => {
    console.log('otherspell에서 받아오는 transIdx : ', transIdx);
    const element = document.querySelector(`#spell-${transIdx}`);
    element?.classList.add(`correct${attack.card.attribute}`)
    console.log("%%%%%%%%%%%%%%%%%%%%%%%%%%%")
    console.log('element 찍히는지 확인', element)
    console.log("%%%%%%%%%%%%%%%%%%%%%%%%%%%")
  }, [transIdx])

    const defaultHP = useSelector((state: RootState) => (state.attack.defaultHp));
    const p1Hp = useSelector((state: RootState) => (state.player.p1!.hp));
    const p2Hp = useSelector((state: RootState) => (state.player.p2!.hp));
    
    // console.log(p1Hp);
    
    const p1HpStyle = {
        width: `${p1Hp/defaultHP*385}px`,
        backgroundColor: p1Hp > 100 ? '#FFF500' : '#FF0000' ,
    }
    const p2HpStyle = {
        width: `${p2Hp/defaultHP*385}px`,
        backgroundColor: p2Hp > 100 ? '#FFF500' : '#FF0000' ,
    }


  return (
      <div className="attack-bg">
        <div className="attack-top-items">
          <div className='first-hp-box'>
              <ProfileHp character={p1Character} level={p1Level}></ProfileHp>
              <div className="first-hp-bar" style={p1HpStyle}></div>
            </div>
            <Timer time={sec}></Timer>
            <div className='second-hp-box'>
              <ProfileHp character={p2Character} level={p2Level}></ProfileHp>
              <div className="second-hp-bar" style={p2HpStyle}></div>
          </div>
        </div>

        <div className="attack-bottom-items">
          {attack.isMine && <img className="myCharacter" style={{width: '400px'}} src={assetImage(`character/${p1Character}_attack.png`)} alt="" /> }
          <div className="SpellandBar">
            <div className="SpellBox">
              <img style={{ width: 800, height: 400}} src={assetImage('InGame/SpellBox.png')} alt="" />
              {showReady && <h1 className="readyText">{p2nickname}님이 주문을 외웁니다</h1>}
              {showStart && <h1 className="startText">START</h1>}
              <div id='origin'>
              <div className="originSpellBox">{spanEl}</div>
            </div>
            </div>
            <div className="spell-bar-box">
              <img src={assetImage('InGame/SkillBar.png')} alt="" style={{width: '100%', height: '140px'}} />
              <div className="cardList">
                {attackCardList.map((card: AttackType, idx: number) => (
                  !(card.isMine) && <img style={{width: '100px', margin: "10px"}} key={idx} src={assetImage(`card/icon/${card.card.code}.png`)} alt="" />
                ))}
              </div>
            </div>
          </div>
          {!attack.isMine && <img className="yourCharacter" style={{width: '400px'}} src={assetImage(`character/${p2Character}_attack.png`)} alt="" /> }
        </div>
        {/* <div className="otherSpellParticle">
          <Particle/>
        </div> */}
      </div>
  )
}

export default OtherSpell;
