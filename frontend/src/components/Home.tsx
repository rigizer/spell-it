import { useContext, useEffect, useRef, useState } from "react";
import { useDispatch, useSelector } from "react-redux";
import { Canvas } from "@react-three/fiber";
import { RootState } from "@/store";

import Friend from "./Friend";

import AddFriendModal from "./Friend/AddFriendModal";
import MatchRequestModal from "./Friend/MatchRequestModal";
import SoundToggleBtn from "@/components/Modules/SoundBtn";

import API from "@/utils/API";
import { revokeTokens } from "@/utils/auth";

import { UserEntityType } from "@/utils/Types";
import { friendsActions } from "@/store/friends";
import { authActions } from "@/store/auth";
import { useLocation, useNavigate } from "react-router";

import HomeScene from "./HomeScene";
import { touchPixelRatio } from "@/utils/homeLayout";
import styles from "./Home.module.css";
import { userActions } from "../store/user";
import { MusicContext, Sound } from "@/store/music";

const Home = () => {
  const navigate = useNavigate();
  const isLogged = useSelector(
    (state: RootState) => state.auth.isAuthenticated
  );
  useEffect(() => {
    if (!isLogged) {
      navigate("/login");
    }
  }, []);

  const { setMusic, bgmOn, setBgmOn, stop } = useContext(MusicContext);
  useEffect(() => {
    setMusic("home");
  }, []);

  // Sound Effect
  const { buttonClick, buttonClickOpt } = Sound();
  const { logoutBtn, logoutOpt, quickStart } = Sound();

  const logout = () => {
    revokeTokens();
    dispatch(userActions.logout());
    dispatch(authActions.logout());
    navigate("/login");
  };

  // 기본 카메라 위치
  // Vector3 {x: 0, y: 3.061616997868383e-16, z: 5}
  const cha_name = useSelector(
    (state: RootState) => state.user.gameCharacter?.englishName
  );
  const userId = useSelector((state: RootState) => state.user.id);
  const matchRequestModalFlag = useSelector(
    (state: RootState) => state.friends.matchRequestModalFlag
  );
  const token = sessionStorage.getItem("token");
  const dispatch = useDispatch();
  const [addFriendModalFlag, setAddFriendModalFlag] = useState<boolean>(false);
  const [friendPopupFlag, setFriendPopupFlag] = useState<boolean>(false);
  const [stopAni, setStopani] = useState(false);
  // const [cnt] =useState(0)

  useEffect(() => {
    setTimeout(() => {
      setStopani(!stopAni);
    }, 1900);
  }, []);

  console.log(stopAni, "stop");
  function openFriendPopup() {
    API.get("member/friend/list", {
      headers: { Authorization: `Bearer ${token}` },
    }).then((res) => {
      const friendList = Array<UserEntityType>();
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
          isPlaying: f.isPlaying,
        };
        friendList.push(friend);
      }
      dispatch(friendsActions.setFriendsList(friendList));
    });
    API.get("member/friend/wait", {
      headers: { Authorization: `Bearer ${token}` },
    }).then(({ data }) => {
      console.log("friend wait list : ", data);
      const friendWaitList = Array<UserEntityType>();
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
          isPlaying: f.isPlaying,
        };
        friendWaitList.push(friendWait);
      }
      dispatch(friendsActions.setFriendWaitsList(friendWaitList));
    });
    setFriendPopupFlag(true);
  }
  function closeFriendPopup() {
    setFriendPopupFlag(false);
  }
  function openAddFriendModal() {
    setAddFriendModalFlag(true);
    console.log(addFriendModalFlag);
  }
  function closeAddFriendModal() {
    setAddFriendModalFlag(false);
  }

  // three 의 기본값은 최대 2배. 터치 기기에서만 더 줄인다
  const [dpr] = useState<number | [number, number]>(() =>
    window.matchMedia("(pointer: coarse)").matches
      ? touchPixelRatio(window.innerWidth, window.innerHeight, window.devicePixelRatio)
      : [1, 2]);

  const canvasRef = useRef<HTMLCanvasElement>(null);

  // 스크롤바 숨김
  useEffect(() => {
    document.body.style.overflow = "hidden";
  }, []);

	const location = useLocation()

  const menu = {
    openFriends: () => {
      openFriendPopup();
      buttonClick();
    },
    logout: () => {
      logout();
      logoutBtn();
    },
  };

  return (
    <div className={`home-sound ${styles.home}`}>
      <Canvas ref={canvasRef} dpr={dpr}>
        <HomeScene
          characterName={cha_name}
          onFriend={menu.openFriends}
          onLogout={menu.logout}
          onQuickStart={closeAddFriendModal}
        />
      </Canvas>
      {/* 3D 메뉴는 키보드와 화면 읽기 프로그램으로 누를 수 없어 같은 일을 하는 버튼을 둔다. 포커스가 오면 보인다 */}
      <nav className={styles.menu} aria-label="메뉴">
        <button type="button" onClick={() => { quickStart(); navigate("/matching"); }}>빠른 시작</button>
        <button type="button" onClick={() => { buttonClick(); navigate("/deck/deck"); }}>덱 설정</button>
        <button type="button" onClick={() => { buttonClick(); navigate("/deck/character"); }}>캐릭터 변경</button>
        <button type="button" onClick={() => { buttonClick(); navigate(`/profile/${userId}`); }}>마이페이지</button>
        <button type="button" onClick={menu.openFriends}>친구</button>
        <button type="button" onClick={menu.logout}>로그아웃</button>
      </nav>
      {friendPopupFlag && (
        <Friend
          openAddFriendModal={openAddFriendModal}
          closeFriendPopup={closeFriendPopup}
        />
      )}
      {addFriendModalFlag && (
        <AddFriendModal closeAddFriendModal={closeAddFriendModal} />
      )}
      {matchRequestModalFlag && <MatchRequestModal />}
      <SoundToggleBtn></SoundToggleBtn>
    </div>
  );
};

export default Home;
