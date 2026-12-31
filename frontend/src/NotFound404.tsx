import { useEffect, useState } from 'react'
import { useSelector } from 'react-redux';
import { Link } from 'react-router'

import { RootState } from '@/store';

import '@/components/Modules/Lobby.css'
import './NotFound404.css'
import { assetImage } from '@/utils/assets';

const NotFound404 = () => {

  const [chrarcter, setCharacter] = useState('CB')
  const [num, setNum] = useState(Math.random())

  // const num = Math.random()
  useEffect(() => {
    console.log(num)
    if(num <= 0.33) {
      setCharacter('CB')
    } else if (num <= 0.66) {
      setCharacter('AK')
    } else {
      setCharacter('LUNA')
    }
    return () => {}
  }, [num])

  const isLogged = useSelector((state: RootState) => (state.auth.isAuthenticated))

  return (
    <div className='not-found-bg'>
      <div className='not-found-bubble'>
        <div className='not-found-bubble-large'>404 NOT FOUND</div>
        <br />
        <div className='not-found-bubble-medium'>여긴 이세계가 아니에요, 마스터!</div>
        <br />
        <br />
        <br />
        <br />
        <br />
        <br />
        <br />
        <br />
        <br />
        <br />
        <br />
        <br />
        <Link className='not-found-bubble-small' to={isLogged ? '/home' : '/'}>홈 </Link> |
        <Link className='not-found-bubble-small' to={isLogged ? '/home' : '/'}> 로그인</Link> |
        <Link className='not-found-bubble-small' to='/signup'> 회원가입</Link>
      </div>
      <div className='not-found-character'>
        <img src={assetImage(`character/${chrarcter}_lose.png`)} alt=""/>
      </div>
    </div>
  )
}
export default NotFound404;