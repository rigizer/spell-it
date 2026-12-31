import { UserEntityType } from '@/utils/Types'
import React, { useContext } from 'react'

import style from './Friend.module.css'
import battleImg from '@/assets/ui/battle.png';
import addUserImg from '@/assets/ui/add-user.png'
import closeBtn from '@/assets/ui/closeBtn.svg'
import onlineDot from '@/assets/ui/online_dot.png'
import offlineDot from '@/assets/ui/offline_dot.png'
import playingDot from '@/assets/ui/playing_dot.png'

import API from '@/utils/API';
import { useDispatch, useSelector } from 'react-redux';
import { friendsActions } from '@/store/friends';
import { RootState } from '@/store';
import { WebSocketContext } from '@/store/websocket';
import { useNavigate } from 'react-router';
import { assetImage } from '@/utils/assets';

type Props = {
  friend: UserEntityType,
  isFriend: boolean,
  acceptFriendRequest: Function,
}

function EachFriend({ friend, isFriend, acceptFriendRequest }: Props) {
  const { send } = useContext(WebSocketContext);
  const dispatch = useDispatch();
  const friends = useSelector((state: RootState) => { return state.friends.friends });
  const friendWaits = useSelector((state: RootState) => { return state.friends.friendWaits });
  const navigate = useNavigate();
  
  const token = sessionStorage.getItem('token');
  const me = useSelector((state: RootState) => state.user);

  function acceptFriend() {
    API.post("member/friend/accept",
      { friendId: friend.id },
      { headers: { Authorization: `Bearer ${token}` } }
    ).then(res => {
      acceptFriendRequest(friend);
      send({
        event: 'friendResponse',
        memberId: me.id,
        nickname: me.nickname,
        data: {
          otherId: friend.id,
        }
      })
    }).catch (err => {
      dispatch(friendsActions.removeFriendWaits(friend.id))
    })
  }

  function matchRequest() {
    if (!friend.isOnline || friend.isPlaying) return;
    dispatch(friendsActions.setIsFriendMatchRequesting(true));
    send({
      event: 'matchRequest',
      memberId: me.id,
      nickname: me.nickname,
      data: {
        otherId: friend.id,
      }
    })
    // 거절이 먼저 도착하지 않도록 바로 이동한다
    navigate('/matching');
  }

  function toProfile() {
    navigate('/profile/' + friend.id);
  }

  return (
    <div className={`${style.EachFriendContainer}`}>
      <button type="button" className={`plain-btn ${style.friendInfoleft}`} onClick={toProfile}>
        <div className={`${style.friendCharacterDiv}`}>
          <img
            className={`${style.friendCharacterImg}`}
            src={assetImage(`character/${friend.gameCharacterEntity?.englishName}_portrait.png`)}
            alt=""
          />
        </div>
        {friend.isOnline ? (
          friend.isPlaying ? (
            <img
              className={`${style.isOnlineDot}`}
              src={playingDot}
              alt=""
            ></img>
          ) : (
            <img
              className={`${style.isOnlineDot}`}
              src={onlineDot}
              alt=""
            ></img>
          )
        ) : (
          <img className={`${style.isOnlineDot}`} src={offlineDot} alt=""></img>
        )}
        <div className={`${style.friendInfoDiv}`}>
          <div className={`${style.friendNickname}`}>{friend.nickname}</div>
          <div className={`${style.friendLevel}`}>Lv.{friend.level}</div>
        </div>
      </button>
      <div className={`${style.friendInfoRight}`}>
        {!isFriend && (
          <div className={`${style.friendBtnDiv}`}>
            <button
              className={`${style.frinedAcceptBtn} ${style.btn}`}
              aria-label="친구 요청 수락"
              onClick={acceptFriend}
            >
              <img src={addUserImg} alt=""></img>
            </button>
          </div>
        )}
        {isFriend && (
          <div className={`${style.friendBtnDiv}`}>
            <button className={`${style.frinedBattleBtn} ${style.btn} ${friend.isOnline && !friend.isPlaying ? style.active : style.disabled}`}
              aria-label="대전 신청"
              aria-disabled={!friend.isOnline || friend.isPlaying}
              onClick={matchRequest}
            >
              <img src={battleImg} alt=""></img>
            </button>
          </div>
        )}
      </div>
    </div>
  );
}

export default EachFriend