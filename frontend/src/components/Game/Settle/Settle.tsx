import react, { useState, useContext, useEffect } from "react";
import { useSelector, useDispatch } from "react-redux";
import { useNavigate } from "react-router";
import attack, { attackActions } from "@/store/attack";
import { RootState } from "@/store/";
import { AttackType } from "@/utils/Types";
import { WebSocketContext } from "@/store/websocket";

import ProfileHp from "../Items/ProfileHp";

import "./Settle.css";
import player, { playerActions } from "@/store/player";
import { settleActions } from "@/store/settle";
import { gameActions } from "@/store/game";
import Skills from "./Skills";
import { MatchStage } from "@/components/MatchScreen";
import { assetImage } from '@/utils/assets';
import { attackDamage, comboBonusPercent } from '@/utils/damage';
import { createTimers } from '@/utils/timers';

function Settle() {
  const dispatch = useDispatch();
  const navigate = useNavigate();

  const { send } = useContext(WebSocketContext);

  const roomId = useSelector((state: RootState) => state.room.roomId);
  const memberId = useSelector((state: RootState) => state.user.id);

  const p1Character = useSelector(
    (state: RootState) => state.player.p1!.gameCharacterEntity.englishName
  );
  const p2Character = useSelector(
    (state: RootState) => state.player.p2!.gameCharacterEntity.englishName
  );

  const defaultHP = useSelector((state: RootState) => state.attack.defaultHp);

  const p1Hp = useSelector((state: RootState) => state.player.p1!.hp);
  const p2Hp = useSelector((state: RootState) => state.player.p2!.hp);

  const p1Deffense = useSelector((state: RootState) => state.game.myDefense);
  const p2Deffense = useSelector((state: RootState) => state.game.otherDefense);

  const attacks = useSelector((state: RootState) => state.game.attacks);

  const p1Level = useSelector((state: RootState) => state.player.p1!.level);
  const p2Level = useSelector((state: RootState) => state.player.p2!.level);

  const percentList = useSelector(
    (state: RootState) => state.settle.percentList
  );
  // console.log("percentList : ", percentList);

  const p1Combo = useSelector((state: RootState) => state.settle.p1Combo);
  const p2Combo = useSelector((state: RootState) => state.settle.p2Combo);
  const p1Bonus = comboBonusPercent(p1Combo);
  const p2Bonus = comboBonusPercent(p2Combo);

  // const settleTurn = useSelector((state: RootState) => state.game.settleTurn)
  
	// const idx = useSelector((state: RootState) => (state.settle.idx));
  const [idx, setIdx] = useState(0);

  const [isCanvas, setIsCanvas] = useState(false);

  // const aniStart = useSelector((state: RootState) => state.settle.aniStart);
  // console.log(aniStart, "아ㅣㄴ");

	const handleIdx = ()=> {
		console.log("작동함?")
		// dispatch(settleActions.addIdx())
		setIdx((prev)=> prev+1)
	}

  // 여러 공격이 한꺼번에 적용되면 0 보다 작아질 수 있다. 너비가 음수면 막대가 줄지 않고 그대로 남는다
  const p1HpStyle = {
    width: `${(Math.max(p1Hp, 0) / defaultHP) * 385}px`,
    backgroundColor: p1Hp > 100 ? "#FFF500" : "#FF0000",
  };
  const p2HpStyle = {
    width: `${(Math.max(p2Hp, 0) / defaultHP) * 385}px`,
    backgroundColor: p2Hp > 100 ? "#FFF500" : "#FF0000",
  };

  // 이번 턴의 idx 번째 공격이 주는 데미지
  const damageOf = (idx: number) => {
    const { card, isMine } = attacks[idx];
    return attackDamage({
      power: card.damage,
      accuracy: percentList[idx],
      combo: isMine ? p1Combo : p2Combo,
      defended: isMine ? p2Deffense : p1Deffense,
      hp: isMine ? p2Hp : p1Hp,
    });
  };

  function settling(idx: number, timers: ReturnType<typeof createTimers>) {
    console.log("데미지 : ", damageOf(idx));

    // 이펙트 사라지게 하기
    const spellEffect = document.querySelector(`.spellEffect-${idx}`);
    timers.after(() => {
      spellEffect?.classList.add("hidden-effect");
      // canvas 실행
      timers.after(() => setIsCanvas(true), 1000);
    }, 2000);
  }

  useEffect(() => {
    console.log("=========");
    console.log("idx : ", idx);
    console.log("=========");
    const timers = createTimers();

    if (idx < attacks.length) {
      console.log("아직 정산 진행중...");
      settling(idx, timers);
      // 모든 스펠 정산 끝
    } else {
      let totalp1d = 0;
      let totalp2d = 0;
      for (let idx = 0; idx < attacks.length; idx++) {
        const d = damageOf(idx);
        if (attacks[idx].isMine) {
          totalp2d += d;
          dispatch(playerActions.p2HpDecrese(d));
        } else {
          totalp1d += d;
          dispatch(playerActions.p1HpDecrese(d));
        }
      }
      timers.after(() => {
        // 피가 한 사람이라도 없으면 result로 이동
        if (p1Hp - totalp1d <= 0 || p2Hp - totalp2d <= 0) {
          console.log("게임 끝!! Result로 이동해야지~");
          // 피가 남아 있으면 ready 턴으로 이동
        } else {
          dispatch(settleActions.percentListClear());
          // dispatch(gameActions.endSettle());
          console.log("Go to Next Turn!");
          // send({
          //     event: 'readyTurn',
          //     roomId: roomId,
          //     memberId: memberId,
          //     data: ''
          // })
        }
        send({
          event: "gameOver",
          roomId: roomId,
          memberId: memberId,
          data: {
            hp: p1Hp - totalp1d,
          },
        });
        // 턴 수 증가
        dispatch(settleActions.addTurnCount());
      }, 1000);
    }
    return timers.clear;
  }, [idx]);

	console.log(attacks, "attackS!!!!!!!!!!!!")
	console.log(attacks[idx], "attacks idx!!!!!!!!!!!1")
  return (
    <>
      {isCanvas && idx < attacks.length ? (
        <Skills
          code={attacks[idx].card.code}
          isMine={attacks[idx].isMine}
          p1Character={p1Character}
          p2Character={p2Character}
          check={true}
          idx={idx}
					handleIdx={handleIdx}
 
        ></Skills>
      ) : (
        <MatchStage>
        <div className="settle-bg">
          <div className="settle-top-itmes">
            <div className="first-hp-box">
              <ProfileHp character={p1Character} level={p1Level}></ProfileHp>
              <div className="first-hp-bar" style={p1HpStyle}></div>
              {p1Bonus > 0 && <div className="combo-bonus">콤보! 데미지 +{p1Bonus}%</div>}
            </div>
            <div className="second-hp-box">
              <ProfileHp character={p2Character} level={p2Level}></ProfileHp>
              <div className="second-hp-bar" style={p2HpStyle}></div>
              {p2Bonus > 0 && <div className="combo-bonus">콤보! 데미지 +{p2Bonus}%</div>}
            </div>
          </div>
          <div className="settle-bottom-items">
            <div className="settle-p1Box">
              <div style={{ display: "inline-flex" }}>
                {attacks.map((attack: AttackType, i: number) => {
                  if (attack.isMine) {
                    return (
                      <img
                        key={i}
                        style={{ height: "100px" }}
                        className={`spellEffect-${i}`}
                        src={assetImage(`effect/${attack.card.code}.png`)}
                        alt="없음,,"
                      />
                    );
                  }
                })}
              </div>
              <img
                className="myCharacter"
                style={{ width: "330px" }}
                src={assetImage(`character/${p1Character}_attack.png`)}
                alt=""
              />
            </div>

            {/* {idx<attacks.length ? <Skills code={attacks[idx].card.code} isMine={attacks[idx].isMine} p1Character={p1Character} p2Character={p2Character}></Skills> : <></>} */}

            <div className="settle-p2Box">
              <div style={{ display: "inline-flex" }}>
                {attacks.map((attack: AttackType, i: number) => {
                  if (!attack.isMine) {
                    return (
                      <img
                        key={i}
                        style={{ height: "100px" }}
                        className={`spellEffect-${i}`}
                        src={assetImage(`effect/${attack.card.code}.png`)}
                        alt="없음,,"
                      />
                    );
                  }
                })}
              </div>
              <img
                className="yourCharacter"
                style={{ width: "330px" }}
                src={assetImage(`character/${p2Character}_attack.png`)}
                alt=""
              />
            </div>
          </div>
        </div>
        </MatchStage>
      )}
    </>
  );
}

export default Settle;
