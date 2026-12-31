import { useState, useContext, useEffect } from "react"
import { useSelector, useDispatch } from "react-redux"

import { userActions } from "@/store/user"
import { RootState } from "@/store/";
import { Sound } from '@/store/music';
import API from "@/utils/API";

import Cards from './Cards'
import Characters from "./Characters";
import style from './index.module.css'

import homeBtnImg from '@/assets/ui/homeBtn.svg';
import characterChangerImg from '@/assets/ui/characterChanges.png'
import deckChangerImg from '@/assets/ui/cardChanges.png'
import { useNavigate, useParams } from "react-router";
import { assetImage } from '@/utils/assets';
import { isTouched, pressable } from '@/utils/pointer';
import { apiErrorMessage } from '@/utils/apiError';
import { SessionExpiredError } from '@/utils/auth';
import { indexInDeck, MAX_DECK_SIZE } from '@/utils/deck';
import { noticeActions } from '@/store/notice';
import CardView from './CardView';
import '@/components/Modules/Lobby.css';

interface CardType {
  attribute: number;
  code: string;
  cost: number;
  damage: number;
  id: number;
  spell: string;
  title: string
}
type GameCharacterType = {
  id : number,
  characterName : string,
  englishName : string,
  stand : string,
  hurt : string,
  attack : string,
  winner : string,
  combo : string,
}

const User = () => {

  const { modeParam } = useParams();

  const token = sessionStorage.getItem("token");

  const dispatch = useDispatch();
  // onClick 이동
  const navigate = useNavigate();
  
  // 전체 캐릭터 목록
  const [characters, setCharacters] = useState<Array<GameCharacterType>>([]);
  // 덱을 받기 전에 바꾸면 저장된 덱을 덮어쓰므로 그때까지는 바꿀 수 없다
  const [isDeckLoaded, setIsDeckLoaded] = useState(false);
  useEffect(() => {
    API.get(
      'game/character',
      { headers: { Authorization: `Bearer ${token}` } }
    )
    .then(({data}) => {
      console.log(data)
      setCharacters(data)
      console.log(characters)
    }).catch((err) => console.log(err))
    API.get<any>("member/info", {
      headers: { Authorization: `Bearer ${token}` },
    })
      .then((res) => {
        console.log("유저정보 가져오기 성공");
        console.log(res.data);
        dispatch(userActions.setMyInfo(res.data));
        setIsDeckLoaded(true);
      })
      .catch((err) => {
        if (err instanceof SessionExpiredError) return;
        dispatch(noticeActions.show({ message: apiErrorMessage(err, '덱을 불러오지 못했습니다.\n새로고침해 주세요.') }));
      })
    return () => {}
  }, [])
    
  // 내 캐릭터
  const character = useSelector((state: RootState) => state.user.gameCharacter);

  // 캐릭터 선택했을 때
  const selectCharacter = (res: GameCharacterType) => {
    // setCharacter(res)
    dispatch(userActions.setCharacter(res));
    /* API 요청 */
    API.put('member/character',
      res ,
      { headers: { Authorization: `Bearer ${token}` } })
    console.log(character)
    console.log(res)
  }
  



  // 내가 선택한 카드
  // const [deck, setDeck] = useState<Array<CardType>>([]);
  const deck = useSelector((state: RootState) => state.user.deck);
  
  const numToAtt = ["wind", "water", "fire", "earth", "light", "dark"]

  // 전체 카드 목록
  const [cards, setCards] = useState<Array<CardType>>([]);
  useEffect(() => {
    API.get(
      'game/card',
      { headers: { Authorization: `Bearer ${token}` } }
      )
      .then(({data}) => {
        console.log(data)
        setCards(data)
        console.log(cards)
      }).catch((err) => console.log(err))
      return () => {}
    }, [])
  
  // 카드 5장 채웠는데 더 선택하려고 할 때 나타나는 shake 효과
  const [isShaking, setIsShaking] = useState(false);
  function shake() {
    setIsShaking(true);
    setTimeout(() => setIsShaking(false), 1000);
  }

  // 카드 클릭했을 때 카드 추가 or 이미 덱에 있으면 삭제 or 경고
  const selectCard = (res: CardType) => {
    if (!isDeckLoaded) return;
    const index = indexInDeck(deck, res);

    if (index >= 0) {
      removeCard(index);
    } else if (deck.length < MAX_DECK_SIZE) {
      // setDeck([...deck, res])
      dispatch(userActions.addCard(res));
      console.log('cardseledted')
      console.log(deck)
    } else {
      shake()
    }
  };
  
  // 선택한 카드 삭제
  const removeCard = (index: number) => {
    if (!isDeckLoaded) return;
    dispatch(userActions.removeCard(index));
    navigator.vibrate?.(200);
  };

  // 터치 화면에서는 카드를 눌러 먼저 읽어 보고, 덱에 넣거나 빼는 것은 버튼으로 한다
  const [viewedCard, setViewedCard] = useState<CardType | null>(null);
  const viewedCardAction = () => {
    if (!viewedCard || !isDeckLoaded) return;
    const index = indexInDeck(deck, viewedCard);
    const close = () => setViewedCard(null);
    if (index >= 0) return { label: '덱에서 빼기', onClick: () => { removeCard(index); close(); } };
    if (deck.length >= MAX_DECK_SIZE) return { label: '덱이 가득 찼어요' };
    return { label: '덱에 넣기', onClick: () => { selectCard(viewedCard); close(); } };
  };

  const [mode, setMode] = useState<boolean>(false);
  useEffect(() => {
    if (modeParam === 'character') {
      setMode(true);
    }
    return () => {

    }
  }, [])
  const switchHandler = () => { 
    console.log('btn click')
    setMode(!mode)
  };
  const toCharacterChange = () => {
    if (mode) return;
    setMode(true);
  }
  const toHome = () => {
    navigate('/home');
  }

  // Sound Effect 
  const { buttonClick, buttonClickOpt } = Sound();

  return (
    <div className={`${style.bg} ${mode ? style.characterMode : style.deckMode}`}>
      <button type="button" aria-label="홈" className={`${style.btn} ${style.homeBtn}`} onClick={()=>{toHome(); buttonClick();}}>
        <img src={homeBtnImg} alt=""></img>
      </button>      {/* { !mode &&  <Cards cards={cards} selectCard={selectCard}/>} */}
      { !mode && <div className={`${style.cardsContainer}`}>
        <Cards cards={cards} selectCard={selectCard} viewCard={setViewedCard}/>
      </div>}

      <div className={`${style.sidebar}`}>
        {/* 선택된 캐릭터 */}
        {/* <div className={isShaking ? `${style.shake}`  : `${style.cardselectcontainer}`}> */}
          <div className={`${style.selectedCharacter}`}>
            <div className={` ${style.characterkBtn}`}>
            {character && <img className={`${style.characterPort}`}
              src={assetImage(`character/${character?.englishName}_portrait.png`)}
              alt="portrait"
            />}
            {character && <button type="button" className={`plain-btn ${style.characterChangerBtn}`} disabled={mode} aria-label="캐릭터 변경"
                onClick={toCharacterChange}>
                <img className={`${style.characterChangerImg} ${!mode ? style.activate : null}`} src={characterChangerImg} alt=""></img>
              </button>}
              </div>
          </div>


          {/* 선택된 카드 덱 */}
        <div className={isShaking ? `${style.shake}`  : `${style.cardselectcontainer}`}>
          <div className={`${style.selectedCards}`} >
            <br />
            <div className={`${style.myDeckTittle}`}>
              <div className={`${style.myDeck}`}>
                My Deck
              </div>
              <button className={`${style.deckBtn} ${style.myDeckSettingBtn}`} disabled={!mode} aria-label="덱 변경" onClick={switchHandler}>
                <img 
                  className={`${style.cardChangerImg} ${mode ? style.activate : null}`} 
                  src={deckChangerImg} alt=""
                />
              </button>
            </div>
            <br />
            <hr />
            <div className={`${style.myDeckContainer}`}>
            {deck.map((item: CardType, index: number) => (
              <div key={index} className={`${style.selectedCardBtnBox} 
              ${!mode ? style[numToAtt[item.attribute]] : null} 
              ${!mode ? style.pointer : null}`}
              {...(!mode && pressable(() => isTouched() ? setViewedCard(item) : removeCard(index)))}>
                <div className={`${style.selectedCardBtn}`}>
                  <div className={`${style.selectedCardBtnImg}`}>
                    <img src={assetImage(`effect/${item.code}.png`)} alt="" />
                  </div>
                  <div className={`${style.selectedCardtitle}`}>{item.title}</div>
                </div>
              </div>
            ))}
              </div>
          </div>
        </div>
      </div>
      { mode && <div className={`${style.characterArea}`}>
        <Characters characters={characters} selectCharacter={selectCharacter}/>
      </div>}
      {viewedCard && <CardView card={viewedCard} action={viewedCardAction()} onClose={() => setViewedCard(null)} />}
    </div>
  )
}

export default User;

