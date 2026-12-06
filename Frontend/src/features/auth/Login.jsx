import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Boxes, Eye, EyeOff, LockKeyhole, Mail, ArrowRight } from 'lucide-react'
import { login } from '../../services/auth'

export default function Login() {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [show, setShow] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const nav = useNavigate()

  async function submit(event) {
    event.preventDefault()
    setError('')
    setBusy(true)
    try {
      await login(email.trim(), password)
      nav('/', { replace: true })
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Unable to sign in. Please try again.')
    } finally {
      setBusy(false)
    }
  }

  return <div className="login-page"><div className="login-decoration"><div className="orb orb-one"/><div className="orb orb-two"/><div className="login-brand"><div className="brand-mark">D</div><div><b>DistribuMind</b><span>WHOLESALE ERP</span></div></div><div className="login-message"><div className="eyebrow">ONE PLATFORM. TOTAL CLARITY.</div><h1>Move your business<br/>forward with <em>insight.</em></h1><p>Manage purchasing, inventory, sales and finance in one connected workspace.</p><div className="login-feature"><span><Boxes size={18}/></span> Connected operations. Smarter decisions.</div></div><div className="login-copy">Built for modern wholesale &amp; distribution teams.</div></div><div className="login-panel"><form className="login-form" onSubmit={submit}><div className="form-symbol"><LockKeyhole/></div><h2>Welcome back</h2><p>Sign in to your workspace to continue.</p><label htmlFor="email">Email address</label><div className="input-wrap"><Mail size={17}/><input id="email" type="email" autoComplete="username" value={email} onChange={e=>setEmail(e.target.value)} required/></div><label htmlFor="password">Password</label><div className="input-wrap"><LockKeyhole size={17}/><input id="password" type={show?'text':'password'} autoComplete="current-password" value={password} onChange={e=>setPassword(e.target.value)} required/><button type="button" onClick={()=>setShow(!show)} aria-label={show?'Hide password':'Show password'}>{show?<EyeOff size={17}/>:<Eye size={17}/>}</button></div>{error&&<div className="error-text" role="alert">{error}</div>}<button className="primary-button login-submit" disabled={busy}>{busy?'Signing in…':'Sign in'} <ArrowRight size={17}/></button><small className="login-legal">Secure sign-in for your DistribuMind workspace.</small></form></div></div>
}
