import { useEffect, useRef, useState } from "react";
import { useDispatch, useSelector } from "react-redux";

import { gameActions } from "@/store/game";
import image1 from "@/assets/minigame/Image1.png";
import "./Blow.css";
import { RootState } from "@/store";
import { assetImage } from '@/utils/assets';
import { blownTime, BLOW_DURATION } from '@/utils/defense';

interface onTimeProp {
  onTime: boolean;
  handleTimer: () => void;
  isDone: boolean;
  handleResult: () => void;
}

const Blow = ({ onTime, handleTimer, isDone, handleResult }: onTimeProp) => {
  const dispatch = useDispatch();

  const [isBlown, setIsBlown] = useState<boolean>(false);
  // 지금까지 바람을 분 시간(ms). 화면 주사율과 상관없이 같은 시간을 불어야 한다
  const blown = useRef<number>(0);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const circleRef = useRef<HTMLImageElement>(null);

  const [isSuccess, setIsSuccess] = useState<boolean>(false);

  const p1Character = useSelector(
    (state: RootState) => state.player.p1!.gameCharacterEntity.englishName
  );

  // 게임 결과를 store에 저장
  useEffect(() => {
    dispatch(gameActions.setMyDefense(isSuccess));
  }, [isSuccess]);

  // 마이크 입력을 분석하기 시작하고, 멈추는 함수를 돌려준다
  const handleMicInput = (stream: MediaStream) => {
    // audioctx를 만들어 web audio api를 사용할 수 있도록 함
    const audioContext = new AudioContext();
    audioContext.resume();
    // 마이크 입력을 받아옴

    // ctx 메서드를 활용하여 source로 만듦
    const source = audioContext.createMediaStreamSource(stream);
    // analyser 생성
    const analyzer = audioContext.createAnalyser();
    analyzer.fftSize = 2048;
    // source에 analyser 연결
    source.connect(analyzer);

    // 주파수 배열
    const bufferLength = analyzer.frequencyBinCount;
    const data = new Uint8Array(bufferLength);

    const canvas = canvasRef.current;

    let frame = 0;
    const stop = () => {
      cancelAnimationFrame(frame);
      audioContext.close();
    };

    // null인 경우 return
    if (!canvas) return stop;

    const canvasWidth = canvas.width;
    const canvasHeight = canvas.height;

    // canvas ctx 생성
    const ctx = canvas.getContext("2d");
    // null인 경우 return
    if (!ctx) return stop;

    const draw = (level: number) => {
      // 맨처음에 전체 삭제
      ctx.clearRect(0, 0, canvasWidth, canvasHeight);
      ctx.fillStyle = "pink";
      level = level * canvasHeight / 100;
      ctx.fillRect(0, canvasHeight - level, canvasWidth, level);
    };

    // 실시간으로 음성 분석하여 막대 그래프를 그리고, 특정 레벨을 넘은 시간을 잰다
    let last = performance.now();
    const drawFrame = () => {
      // 애니메이션 프레임을 그림(부드러운..)
      frame = requestAnimationFrame(drawFrame);
      // 현재 음성의 주파수 데이터 가져오기
      analyzer.getByteFrequencyData(data);

      const sum = data.reduce((acc, cur) => acc + cur, 0);
      const level = sum / data.length;
      draw(level);

      const now = performance.now();
      const time = blownTime(level, now - last);
      last = now;
      circleRef.current?.classList.toggle("active", time > 0);
      if (time > 0) {
        blown.current += time;
        setIsBlown(true);
        if (blown.current >= BLOW_DURATION) setIsSuccess(true);
      }
    };
    drawFrame();
    return stop;
  };

  useEffect(() => {
    // 게임이 끝나면 마이크를 쓰지 않는다
    if (isDone) return;
    let stream: MediaStream | null = null;
    let stopAnalysis: (() => void) | undefined;
    let isOver = false;
    const release = () => {
      stopAnalysis?.();
      stream?.getTracks().forEach((track) => track.stop());
    };
    // 마이크 권한 요청이 우선시(크롬 법칙에 따라 필수)
    // HTTPS 가 아니면 mediaDevices 가 없다
    navigator.mediaDevices
      ?.getUserMedia({ audio: true })
      .then((newStream) => {
        // stream을 받아왔을 때
        stream = newStream;
        if (isOver) {
          release();
          return;
        }
        // onTime 값이 true일 때 handleMicInput 함수를 실행
        if (onTime) {
          stopAnalysis = handleMicInput(stream);
        }
      })
      .catch((error) => console.error(error));
    // 게임이 끝나거나 화면을 벗어나면 마이크 입력 중단
    return () => {
      isOver = true;
      release();
    };
  }, [onTime, isDone]);

  return (
    <div>
      <div className="attack-bottom-itmes">
        <div style={{ display: "flex", flexDirection: "column" }}>
          <img
            className="myCharacter"
            style={{ width: "400px" }}
            // src={require(`@/assets/character/AK_attack.png`)}
            src={assetImage(`character/${p1Character}_attack.png`)}
            alt=""
          />
        </div>
        <div className="SpellandBar">
          <div className="SpellBox">
            <img
              style={{ width: 800, height: 400 }}
              src={assetImage('InGame/SpellBox.png')}
              alt=""
            />
            <div id="origin">
              <div className="explain">
                {/* {onTime ? <div>{clicked}</div> : <></>} */}
                {onTime && !isBlown && <div>바람을 불어 마법진을 파괴하세요</div>}
              </div>
              <div className="canvas-box">
                {!onTime && !isDone ? (
                  <div>상대의 마법을 약화시키세요</div>
                  // <></>
                ) : (
                  <>
                    <img className="spellimg" src={image1} alt="img" ref={circleRef} />
                    <canvas className="blowBar" ref={canvasRef} width={2} height={2} />
                  </>
                )}
              </div>
              {isDone ? (
                isSuccess ? (
                  <div className="win-box">성공</div>
                ) : (
                  <div className="lose-box">실패</div>
                )
              ) : (
                <></>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default Blow;
