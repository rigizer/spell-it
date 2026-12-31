import React, { useState } from 'react'
import '@/components/Modules/Lobby.css'
import { useVisibleArea } from '@/utils/visibleArea'
import style from './Profile.module.css'
import closeBtn from '@/assets/ui/closeBtn.svg'
import modalBackgroundImg from '@/assets/profile/modalBody.svg'
import { UserType } from '@/utils/Types';
import { Sound } from '@/store/music';
import API from '@/utils/API';
import { apiErrorMessage } from '@/utils/apiError';

type Props = {
    closeModal: Function,
    user: UserType,
    modProp: string,
    modifyMyInfo: Function,
}

function Modal({ closeModal, user, modProp, modifyMyInfo }: Props) {
    const token = sessionStorage.getItem('token');
    useVisibleArea();
    const [nickname, setNickname] = useState<string>(user.nickname);
    const [profileMsg, setProfileMsg] = useState<string>(user.profileMsg);

    function changeNickname(event: any) {
        setNickname(event.target.value);
    }
    function changeProfileMsg(event: any) {
        setProfileMsg(event.target.value);
    }
    function modProfile() {
        API.put(`member/info`, { nickname, profileMsg }, { headers: { Authorization: `Bearer ${token}` } })
            .then(res => {
                modifyMyInfo(nickname, profileMsg);
                closeModal();
            }).catch(err => {
                alert(apiErrorMessage(err, '정보 변경에 실패했습니다.'));
            })
    }

    // Sound Effect 
    const { buttonClick, buttonClickOpt } = Sound();

    return (
        <div className={`${style.modalContainer} visible-area`} role="dialog" aria-modal="true" aria-label={modProp === 'nickname' ? '별명 변경' : '상태메시지 변경'}>
            <button type="button" className={`plain-btn ${style.closeBtn}`} aria-label="닫기" onClick={() => {closeModal(); buttonClick();}}><img src={closeBtn} alt="" /></button>
            <img className={`${style.modalBodyBackgroundImg}`} src={modalBackgroundImg} alt='' />
            <form className={`${style.modalBody} lobby-frame`} onSubmit={(e) => { e.preventDefault(); modProfile(); buttonClick(); }}>
                <div className={`${style.modalTitle} ${style.noDrag}`}>
                    {modProp === 'nickname' && '별명 변경'}
                    {modProp === 'profileMsg' && '상태메시지 변경'}
                </div>
                {modProp === 'nickname' &&
                    <div className={`${style.modalInputRow}`}>
                        <label htmlFor="profile-nickname" className={`${style.modalInputTitle} ${style.noDrag}`}>
                            별명
                        </label>
                        <div className={`${style.modalInputDiv}`}>
                            <input id="profile-nickname" type="text" autoComplete="nickname" enterKeyHint="done" className={`${style.modalInput}`} value={nickname} onChange={changeNickname}></input>
                        </div>
                    </div>}
                {modProp === 'profileMsg' &&
                    <div className={`${style.modalInputRow}`}>
                        <label htmlFor="profile-msg" className={`${style.modalInputTitle} ${style.noDrag}`}>
                            상태메세지
                        </label>
                        <div className={`${style.modalInputDiv}`}>
                            <input id="profile-msg" type="text" autoComplete="off" enterKeyHint="done" className={`${style.modalInput}`} value={profileMsg} onChange={changeProfileMsg}></input>
                        </div>
                    </div>}
                <div className={`${style.modalInputRow}`}>
                    <button type="button" className={`plain-btn ${style.modalBtn} ${style.cancleBtn} ${style.noDrag}`} onClick={() => { closeModal(); buttonClick();}}>취소</button>
                    <button type="submit" className={`plain-btn ${style.modalBtn} ${style.confirmBtn} ${style.noDrag}`}>변경</button>
                </div>
            </form>
        </div>
    )
}

export default Modal