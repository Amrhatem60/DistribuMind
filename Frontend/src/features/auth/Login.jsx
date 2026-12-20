import {useI18n} from '../../i18n/LocaleProvider'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Boxes, Eye, EyeOff, LockKeyhole, Mail, ArrowRight } from 'lucide-react'
import { login } from '../../services/auth'

export default function Login() {
  const {t:localizeUi}=useI18n('biSuite')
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

  return <div className="login-page"><div className="login-decoration"><div className="orb orb-one"/><div className="orb orb-two"/><div className="login-brand"><div className="brand-mark">D</div><div><b>DistribuMind</b><span>{localizeUi("WHOLESALE ERP")}</span></div></div><div className="login-message"><div className="eyebrow">{localizeUi("ONE PLATFORM. TOTAL CLARITY.")}</div><h1>{localizeUi("Move your business")}<br/>{localizeUi("forward with")+" "}<em>{localizeUi("insight.")}</em></h1><p>{localizeUi("Manage purchasing, inventory, sales and finance in one connected workspace.")}</p><div className="login-feature"><span><Boxes size={18}/></span>{" "+localizeUi("Connected operations. Smarter decisions.")}</div></div><div className="login-copy">{localizeUi("Built for modern wholesale & distribution teams.")}</div></div><div className="login-panel"><form className="login-form" onSubmit={submit}><div className="form-symbol"><LockKeyhole/></div><h2>{localizeUi("Welcome back")}</h2><p>{localizeUi("Sign in to your workspace to continue.")}</p><label htmlFor="email">{localizeUi("Email address")}</label><div className="input-wrap"><Mail size={17}/><input id="email" type="email" autoComplete="username" value={email} onChange={e=>setEmail(e.target.value)} required/></div><label htmlFor="password">{localizeUi("Password")}</label><div className="input-wrap"><LockKeyhole size={17}/><input id="password" type={show?'text':'password'} autoComplete="current-password" value={password} onChange={e=>setPassword(e.target.value)} required/><button type="button" onClick={()=>setShow(!show)} aria-label={show?localizeUi("Hide password"):localizeUi("Show password")}>{show?<EyeOff size={17}/>:<Eye size={17}/>}</button></div>{error&&<div className="error-text" role="alert">{error}</div>}<button className="primary-button login-submit" disabled={busy}>{busy?localizeUi("Signing in…"):localizeUi("Sign in")} <ArrowRight size={17}/></button><small className="login-legal">{localizeUi("Secure sign-in for your DistribuMind workspace.")}</small></form></div></div>
}
