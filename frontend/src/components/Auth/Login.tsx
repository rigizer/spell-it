import { useState, ChangeEvent, FormEvent, useContext, useEffect } from "react";
import { useNavigate } from "react-router";
import { useDispatch } from "react-redux";

import { userActions } from "@/store/user";
import { friendsActions } from "@/store/friends";
import { MusicContext, Sound } from '@/store/music';
import API from "@/utils/API";
import { apiErrorMessage } from "@/utils/apiError";
import { saveTokens } from "@/utils/auth";
import { useVisibleArea } from "@/utils/visibleArea";
import "./Login.css";
import { UserEntityType } from "@/utils/Types";
import { authActions } from "@/store/auth";
import SoundToggleBtn from "@/components/Modules/SoundBtn"

import Logo from '../../assets/ui/logo.png'

const Login = () => {
  const navigate = useNavigate();
  const dispatch = useDispatch();
  const [id, setId] = useState("");
  const [pw, setPw] = useState("");

  // Sound Effect
  const { login, loginOpt } = Sound();



  useVisibleArea();

  // 애니메이션용
  const [ani, setAni] = useState(false);

  const idChangeHandler = (event: ChangeEvent<HTMLInputElement>) => {
    setId(event.target.value);
  };

  const pwChangeHandler = (event: ChangeEvent<HTMLInputElement>) => {
    setPw(event.target.value);
  };

  const submitHandler = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    console.log("login btn");
    // 로그인
    API.post<any>("auth/login", { email: id, password: pw })
      .then((res) => {
        setAni(true);
        const token = res.data.accessToken;
        saveTokens(res.data);
        // 내 정보 가져와서 store/user에 저장
        API.get<any>("member/info", {
          headers: { Authorization: `Bearer ${token}` },
        })
          .then((res) => {
            console.log("myInfo: ", res);
            console.log("유저정보 가져오기 성공");
            console.log(res.data);
            dispatch(userActions.setMyInfo(res.data));
            API.get('member/friend/list', { headers: { Authorization: `Bearer ${token}` }, })
              .then((res) => {
                for (let f of res.data) {
                  const friend: UserEntityType = {
                    deck: [],
                    exp: f.exp,
                    gameCharacterEntity: f.gameCharacterEntity,
                    id: f.id,
                    level: f.level,
                    nickname: f.nickname,
                    playCount: f.playCount,
                    winCount: f.winCount,
                    loseCount: f.loseCount,
                    drawCount: f.drawCount,
                    profileMsg: f.profileMsh,
                    isOnline: f.isOnline,
                    isPlaying: f.isPlaying
                  }
                  dispatch(friendsActions.fillFriendsList(friend));
                }
              })
            API.get('member/friend/wait', { headers: { Authorization: `Bearer ${token}` }, })
              .then(({ data }) => {
                console.log("friend wait list : ", data);
                for (let f of data) {
                  const friendWait: UserEntityType = {
                    deck: [],
                    exp: f.exp,
                    gameCharacterEntity: f.gameCharacterEntity,
                    id: f.id,
                    level: f.level,
                    nickname: f.nickname,
                    playCount: f.playCount,
                    winCount: f.winCount,
                    loseCount: f.loseCount,
                    drawCount: f.drawCount,
                    profileMsg: f.profileMsh,
                    isOnline: f.isOnline,
                    isPlaying: f.isPlaying
                  }
                  dispatch(friendsActions.fillFriendWaitsList(friendWait));
                }
            })
          }).then(() => {
						setAni(!ani)
            setTimeout(() => {
              dispatch(authActions.login());
              // navigate("/home");
							navigate("/home", {state: {from: '/login'}});
            }, 700);
          })
          .catch((err) => {
            console.log(err);
          });
      })
      .catch((err) => {
        // 401 이면 본문이 없다. 여러 번 틀려 제한되었으면 서버가 이유를 알려준다
        alert(apiErrorMessage(err, err.response?.status === 429
          ? "로그인 시도가 너무 많습니다. 잠시 후 다시 시도해 주세요."
          : "아이디와 비밀번호를 확인해주세요"));
        console.log(err);
      });
  };

  const toSignup = () => {
    navigate("/signup");
  };

  const toHome = () => {
    navigate("/home");
  };

  const { setMusic } = useContext(MusicContext);
  // 스크롤바 숨김
	useEffect(() => {
    setMusic("login");
    document.body.style.overflow = "hidden"
  }, []);

  return (
    // <div className="bigcontainer">
    <div className="auth-bg visible-area">
      <div className={ani ? "holedown" : ""}></div>
      <div className="login-box">
        <img src={Logo} alt="logo" className="loginLogo"/>
        <br />
        <form action="submit" className="login-form" onSubmit={submitHandler}>
          <div className="signupRow">
            <div>
              <label htmlFor="login-id">ID</label>
            </div>
            <div>
              <input
                id="login-id"
                className="loginInput"
                type="email"
                autoComplete="username"
                autoCapitalize="none"
                onChange={idChangeHandler}
              />
            </div>
          </div>

          <div className="signupRow">
            <div>
              <label htmlFor="login-pw">PW</label>
            </div>
            <div>
              <input
                id="login-pw"
                className="loginInput"
                type="password"
                autoComplete="current-password"
                enterKeyHint="go"
                onChange={pwChangeHandler}
              />
            </div>
          </div>
          <div className="signupRow">
            <button type="submit" className="signupBtn" onClick={() => login()}>
              LOGIN
            </button>
          </div>
        </form>
        {/* <img src={kakao} alt="kakao" className="mouse-hover" onClick={onKakao}/> */}
        <button type="button" onClick={toSignup} className="signupBtn">
          SIGN UP
        </button>
      </div>
      
      <SoundToggleBtn></SoundToggleBtn>
    </div>
    // </div>
  );
};

export default Login;
