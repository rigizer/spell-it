import { useEffect, useState, useContext, useRef } from 'react'
import { useDispatch, useSelector } from "react-redux";

import { RootState } from '@/store'
import { AttackType } from '@/utils/Types'
import { WebSocketContext } from '@/store/websocket'
import { getValidToken } from '@/utils/auth'
import { VOICE_API_URL } from '@/utils/config'
import { comboFromEmotion } from '@/utils/damage'
import { createTimers } from '@/utils/timers'
import { startWavRecording, type WavRecording } from '@/utils/wavRecorder'

import './Spell.css'
import Timer from "@/components/Game/Items/Timer";
import ProfileHp from "../Items/ProfileHp";
import { settleActions } from '@/store/settle';
import { gameActions } from '@/store/game';
import { assetImage } from '@/utils/assets';

const COMBO_SECONDS = 5;
const ANALYSIS_TIMEOUT = 10000;

// 외침을 분석해 콤보 값(0~1)을 돌려준다
const analyzeVoice = async (wav: Blob, signal: AbortSignal) => {
  const body = new FormData();
  body.append('blob', wav, 'audio.wav');
  const res = await fetch(`${VOICE_API_URL}/voicetest`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${await getValidToken()}` },
    body,
    signal,
  });
  if (!res.ok) throw new Error(`voicetest ${res.status}`);
  return comboFromEmotion(await res.json());
};

const MyCombo = ({attack}: {attack: AttackType}) => {
    const dispatch = useDispatch();
    const { send } = useContext(WebSocketContext);

    const roomId = useSelector((state: RootState) => state.room.roomId)
    const memberId = useSelector((state: RootState) => state.user.id)

    // 콤보 턴 종료: 분석에 실패하면 보너스 없이, 턴은 한 번만 넘어간다
    const finished = useRef<boolean>(false);
    const finishCombo = (combo: number) => {
      if (finished.current) return;
      finished.current = true;
      dispatch(settleActions.setP1Combo(combo));
      send({
        event: 'comboEnd',
        roomId: roomId,
        memberId: memberId,
        data: ''
      });
      dispatch(gameActions.endCombo());
      dispatch(gameActions.setIdx());
    }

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
      width: `${p1Hp/defaultHP*385}px`,
      backgroundColor: p1Hp > 100 ? '#FFF500' : '#FF0000' ,
    }
    const p2HpStyle = {
        width: `${p2Hp/defaultHP*385}px`,
        backgroundColor: p2Hp > 100 ? '#FFF500' : '#FF0000' ,
    }


    // 타이머
    const [sec, setSec] = useState<number>(COMBO_SECONDS);

    useEffect(() => {
      const timers = createTimers();
      const controller = new AbortController();
      let recording: WavRecording | null = null;
      let isOver = false;

      // 음성 분석 서버가 없으면 녹음하지 않는다
      if (VOICE_API_URL) {
        startWavRecording()
          .then((started) => {
            // 권한 허용이 늦어 이미 시간이 끝났으면 녹음하지 않는다
            if (isOver) started.cancel();
            else recording = started;
          })
          .catch((err) => console.log('녹음 시작 실패', err));
      }

      const countdown = timers.every(() => setSec((sec) => sec - 1), 1000);
      timers.after(() => {
        clearInterval(countdown);
        isOver = true;
        if (!recording) {
          finishCombo(0);
          return;
        }
        // 응답이 늦거나 녹음이 끝나지 않아도 턴은 넘어간다
        timers.after(() => {
          controller.abort();
          finishCombo(0);
        }, ANALYSIS_TIMEOUT);
        recording.stop()
          .then((wav) => analyzeVoice(wav, controller.signal))
          .catch((err) => {
            console.log('음성분석 실패, 콤보 보너스 없이 진행', err);
            return 0;
          })
          .then(finishCombo);
      }, COMBO_SECONDS * 1000);

      return () => {
        isOver = true;
        finished.current = true;
        timers.clear();
        controller.abort();
        recording?.cancel();
      };
    }, []);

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
                src={assetImage(`character/${p1Character}_attack.png`)}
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
                    src={assetImage(`character/${p1Character}_combo.png`)}
                    alt=""
                  />
                  <div className="prior">
                    <div>추가타!!</div>
                    <div>분노의 외침을 들려주세요</div>
                    {VOICE_API_URL && (
                      <div className="voiceNotice">
                        화난 듯 크게 외치면 추가 데미지를 얻을 수도 있어요<br />
                        목소리는 서버에서 분석만 하고 저장하지 않아요
                      </div>
                    )}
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
                    card.isMine && (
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

export default MyCombo;