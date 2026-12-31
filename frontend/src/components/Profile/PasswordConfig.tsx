import { useContext, useState } from 'react'
import style from './Profile.module.css'
import closeBtn from '@/assets/ui/closeBtn.svg'
import { UserType } from '@/utils/Types'
import { Sound } from '@/store/music';

import API from '@/utils/API'
import { apiErrorMessage } from '@/utils/apiError'
import { getAccessToken, saveTokens } from '@/utils/auth'
import { WebSocketContext } from '@/store/websocket'

type Props = {
    backToProfile: Function,
    user: UserType,
}

function PasswordConfig({ backToProfile, user }: Props) {
    const token = sessionStorage.getItem("token");
    const { send } = useContext(WebSocketContext);

    const [currentPw, setCurrentPw] = useState<string>('');
    const [newPw, setNewPw] = useState<string>('');
    const [newPwChk, setNewPwChk] = useState<string>('');

    const modifyPassword = () => {
        if (newPw !== newPwChk) {
            alert('비밀번호 확인해주세요');
            return;
        }
        API.put<any>('auth/changepwd', {
            originPassword: currentPw,
            password: newPw,
            passwordConfirm: newPwChk,
        }, { headers: { Authorization: `Bearer ${token}` } })
            .then((res) => {
                // 이전 토큰은 모두 무효가 되므로 새 토큰으로 이어서 쓴다. 다른 기기는 다시 로그인해야 한다
                if (getAccessToken()) {
                    saveTokens(res.data);
                    send({ event: 'auth', data: { token: res.data.accessToken } });
                }
                alert('비밀번호가 변경되었습니다.');
                backToProfile();
            }).catch(err => {
                console.log(err);
                if (!getAccessToken()) return; // 다시 로그인해야 한다는 안내가 따로 나온다
                alert(apiErrorMessage(err, '비밀번호를 변경하지 못했습니다. 잠시 후 다시 시도해 주세요.'));
        })
    }

    // Sound Effect 
    const { buttonClick, buttonClickOpt } = Sound();
    
  return (
    <div className={`${style.passwordConfigContainer}`}>
        <img className={`${style.closeBtn}`} src={closeBtn} alt='close' onClick={() => {backToProfile(); buttonClick();}}></img>
          <div className={`${style.passwordConfigTitle}`}>
            <div className={`${style.bigSize}`}>개인정보 수정</div>
          </div>
          <div className={`${style.passwordConfigRow} ${style.passWordConfigEmail}`}>
            <div className={`${style.passwordConfigName}`}>이메일</div>
            <div className={`${style.passwordConfigInfo}`}>{user.email}</div>
          </div>
          <div className={`${style.passwordConfigRow}`}>
            <div className={`${style.passwordConfigName}`}>현재 비밀번호</div>
              <input type='password' className={`${style.passwordConfigInput}`} onChange={(e) => {
                  setCurrentPw(e.target.value);
            }}></input>
          </div>
          <div className={`${style.passwordConfigRow}`}>
            <div className={`${style.passwordConfigName}`}>새 비밀번호</div>
            <input type='password' className={`${style.passwordConfigInput}`}onChange={(e) => {
                  setNewPw(e.target.value);
            }}></input>
          </div>
          <div className={`${style.passwordConfigRow}`}>
            <div className={`${style.passwordConfigName}`}>새 비밀번호 확인</div>
            <input type='password' className={`${style.passwordConfigInput}`}onChange={(e) => {
                  setNewPwChk(e.target.value);
            }}></input>
          </div>
          <div className={`${style.passwordConfigRow}`}>
            <button className={`${style.btn} ${style.modPassword}`} onClick={() => {modifyPassword(); buttonClick();}}>비밀번호 변경</button>
          </div>
        </div>
  )
}

export default PasswordConfig